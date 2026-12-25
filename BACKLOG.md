# openflexo-eclipse — Backlog

Features and evolutions to develop in openflexo-eclipse, the Eclipse plug-in for FML. Known bugs go to `KNOWN_DEFECTS.md`
(identifiers `ECLIPSE-D-<n>`), not here. What the FML language server itself does is recorded in openflexo-core (`CORE-F-<n>`).

Identifiers are stable and never reused: `ECLIPSE-F-<n>`.

Status legend: `TODO` · `IN PROGRESS` · `BLOCKED` · `NOT REPRODUCED` · `DONE` · `DEFERRED`.

---

## Editor

### ECLIPSE-F-1 — FML in Eclipse: editor backed by the FML language server  ·  `DONE`

**GitHub:** [openflexo-team/openflexo-eclipse#2](https://github.com/openflexo-team/openflexo-eclipse/issues/2)

**Problem (2026-12-22).** VS Code has an extension for FML (openflexo-vscode), Eclipse has nothing.

**Decided with the user (2026-12-22).**
- A repository of its own, `openflexo-eclipse`, with a p2 update site, built with **Tycho** (an exception to "Gradle only").
- Eclipse **2024-06** or later. LSP4E for the protocol, TM4E for the colouring, the grammar of the VS Code extension.
- The server is the `dist` of `fml-lsp`, embedded in the plug-in, run by the Java that runs Eclipse (preference to change it).
- One feature per technology adapter, as the VS Code extensions (`ECLIPSE-F-2`).

**Phases.** (1) editor, embedded server, diagnostics, completion, colouring, FML and FML-RT only; (2) server: several projects
(`CORE-F-44`) and output folders (`CORE-F-39`), the grammar moved into the distribution of `fml-lsp`; (3) adapters
(`ECLIPSE-F-2`); (4) CI and publication (`ECLIPSE-F-3`); (5) view FML (`ECLIPSE-F-4`).

**Progress (2026-12-22).** Phases 1 and 2 built: update site and tests in a real Eclipse (diagnostics, colouring, completion, a
project created while the server runs and a unit created in it, then changed without its editor), preference page, restart command. The plug-in sends
`workspace/didChangeWatchedFiles` from the resource changes, LSP4E refusing the dynamic registration of the server.

**Acceptance criteria.** With the plug-in installed, opening `Foo.fml/Foo.fml` of a project shows its colouring, the
diagnostics of the server and its completion; a preference page sets the Java, the options of the JVM and a local server; a
command restarts the server.

**Resolution (2026-12-23).** The five phases are done, and the plug-in is used by the user in an Eclipse 2026-09: diagnostics, completion,
colouring, adapters, outline, preference page. It is published on downloads.openflexo.org (`ECLIPSE-F-3`). The restart of the server is tested with
the outline (`TestFMLOutline`); the preference page has no test.

### ECLIPSE-F-5 — An editor named "FML Editor"  ·  `DONE`

**GitHub:** [openflexo-team/openflexo-eclipse#6](https://github.com/openflexo-team/openflexo-eclipse/issues/6)

**Problem.** A FML file opened in the editor of Eclipse named "Generic Code Editor", with its icon: nothing said it is FML.

**Done (2026-12-23).** The plug-in declares its own editor (`org.openflexo.eclipse.fml.editor`), on the class of the
generic editor (extended since for the outline, `ECLIPSE-F-4`): same colouring, diagnostics, completion and keys. The toolbar buttons that Eclipse gives to the generic editor by its id
are declared again for ours. The tab and the `.fml` files have the FML icon of the application. "Find References" is not in its context menu: the server does not answer it.

**Limit.** The class is internal to Eclipse (it is the same in 2024-06 and 2026-09): a later version may move it, and FML files would then not
open. The test of the editor shows it. "Open With > Generic Code Editor" stays available.

### ECLIPSE-F-6 — FML in the colours of VS Code  ·  `DONE`

**GitHub:** [openflexo-team/openflexo-eclipse#7](https://github.com/openflexo-team/openflexo-eclipse/issues/7)

**Problem.** The default theme of TM4E (Solarized Light) gives FML other colours than VS Code.

**Done (2026-12-23).** The plug-in brings two TM4E themes, `themes/fml-light.css` and `themes/fml-dark.css`, with the colours of Light+ and
Dark+ for the scopes of the grammar, associated with `source.fml` only. A theme the user chose for FML is kept. A scope added to the
grammar with another colour in VS Code must be added to both files.

## Technology adapters

### ECLIPSE-F-2 — One feature per technology adapter  ·  `DONE`

**GitHub:** [openflexo-team/openflexo-eclipse#3](https://github.com/openflexo-team/openflexo-eclipse/issues/3)

**Done (2026-12-23).** Features **FML JSON**, **FML CSV**, **FML DocX** and **FML OWL**, as the VS Code extensions (`VSCODE-F-1`). Each has one
plug-in without code, holding the `lsp-bundle` of its adapter (`BUILD-F-10`) and declaring it through the extension point
`org.openflexo.eclipse.fml.technologyAdapters` of the main plug-in. The jars go to the classpath of the server with the rules of VS Code:
the server first, a library brought by several adapters once, in its highest version. Differences of versions are written in the Error Log.

A preference gives folders of bundles built locally: they replace the one of the installed adapter of the same name. The preference page
shows the adapters in use, with their version and origin; what serves to develop OpenFlexo is in a group of its own.

**Verified.** In a real Eclipse, a unit that uses the four adapters shows no error but the one put in it; with an adapter that is not
installed, that one is reported. `BillOfMaterials` of `mom-challenge` goes from 30 diagnostics to none, in 2.9 s either way.

**To add an adapter.** See `ECLIPSE-F-7`.

### ECLIPSE-F-7 — A feature for every technology adapter  ·  `DONE`

**GitHub:** [openflexo-team/openflexo-eclipse#8](https://github.com/openflexo-team/openflexo-eclipse/issues/8)

**Done (2026-12-24).** 21 adapters instead of 4: the Eclipse side of `VSCODE-F-6` (openflexo-vscode), which holds the decisions. The plug-ins, the
features, their places in `pom.xml` and `site/category.xml`, `adapters.properties` (read by `scripts/Prepare.java`), the manifest of the tests
and the table of the README are written by `scripts/make-adapters.js` of openflexo-vscode from its catalogue `adapters.json`.

**Verified (2026-12-24, server and bundles of Artifactory).** The build gives 22 features, and the 20 tests pass in a real Eclipse with all the
adapters installed. The update site is 203 MB.

## Build and delivery

### ECLIPSE-F-3 — Jenkins job and publication of the update site  ·  `DONE`

**GitHub:** [openflexo-team/openflexo-eclipse#4](https://github.com/openflexo-team/openflexo-eclipse/issues/4)

Build and test on Jenkins, publication of the update site on downloads.openflexo.org. The download page must give the install steps
of the README: with "Contact all update sites" checked, p2 upgraded the platform of a user's Eclipse, which no longer started
(2026-12-22).

**Design (2026-12-23), that of `VSCODE-F-3` and `VSCODE-F-4`.** A job `openflexo-eclipse-3.0`, downstream of the JSON, CSV, DocX and OWL adapters,
runs `scripts/ci.sh` under Xvnc: server and adapters from Artifactory, build, tests in a real Eclipse. It publishes on demand (`PUBLISH`) to
`FML-Eclipse/<version>/` of downloads.openflexo.org: the zip of the site in a folder per day, and `update-site/`, at a fixed address that
Eclipse reads to find updates. The version is `3.0.0.<date and time>`, so each build updates the previous ones. A Java 21 of the agent is
used if there is one; if not, it is downloaded, as Maven is, at a fixed version whose digest is checked.

**Checked locally (2026-12-23).** `scripts/ci.sh` with the local server and adapters, publication not sent: 12 tests, and p2 lists the five
features of the prepared site.

**Progress (2026-12-23).** The job is created (view 3.0) and started by the adapters. Build #1 stopped at once: the agent has no `curl` and no
JDK 21 in `/usr/lib/jvm`; the downloads are now done by the Java 17 of the job (`scripts/Download.java`). The same script, run locally with the
server and the adapters published by that cascade, passes.

**First publication (2026-12-23).** Build #2 is green (12 tests under Linux). Build #3 published `3.0.0.202612231133`; the main feature and the four
adapters install from `https://downloads.openflexo.org/FML-Eclipse/3.0-SNAPSHOT/update-site/` in a new Eclipse 2024-06. The Jenkins machines have
no JDK 21 (checked): the one downloaded stays in the workspace of the job. The page of the download
server gives the install steps (`WEB-F-23`).

## Views

### ECLIPSE-F-4 — The outline of a unit with the natures and the icons of OpenFlexo  ·  `DONE`

**GitHub:** [openflexo-team/openflexo-eclipse#5](https://github.com/openflexo-team/openflexo-eclipse/issues/5)

**Problem.** The outline of LSP4E only has the kinds of the protocol: a model slot, a role and a computed property look alike.

**Decided with the user (2026-12-23).** In the Outline view of Eclipse, for FML files only, rather than in a view of its own as in VS Code
(`VSCODE-F-5`). A selection goes to the declaration; the tree follows the caret, unless "Link with Editor" is off.

**Done (2026-12-23).** `FMLEditor` extends the generic editor of Eclipse and gives `FMLOutlinePage` to the Outline view. The page asks the
server for `fml/outline` (interface `FMLServer`) after each analysis, seen by the diagnostics the server publishes. The 62 icons are those of the
VS Code extension, written in both repositories by its `scripts/MakeFMLIcons.java`.
- The tree is all open at first; what the user closed stays closed, also when the caret is in it (the closed node is then selected). A
  renamed concept is another node: it opens again.
- While the text does not parse, the last tree stays, its places following the text. A file renamed so that it is no unit any more has no tree.
- "Link with Editor" is one setting for all the editors, on by default.

**Limits.** The objects of a technology (a JSON model slot...) have the generic icons: theirs are in the user interface modules of the adapters.
`Ctrl+O` and "Open With > Generic Code Editor" show the outline of LSP4E. The view is empty, without a message, until the first analysis.
The generic editor is a class internal to Eclipse, now extended and no longer only named: if a later Eclipse moves it, the plug-in must be built again.
