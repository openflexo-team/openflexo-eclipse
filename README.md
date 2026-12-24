# FML (OpenFlexo) for Eclipse

Support of FML, the modeling language of OpenFlexo, in Eclipse (2024-06 or later): an **FML Editor**, which is the generic editor of Eclipse, backed by the OpenFlexo
FML language server (`fml-lsp` of openflexo-core) through LSP4E, and coloured by TM4E.

## What it gives

Diagnostics, completion and the other features of the server for the units `Foo.fml/Foo.fml` of the projects of the workspace,
and syntax colouring. The Outline view shows the objects of the unit with the icons of OpenFlexo; a selection goes to the declaration, and the
tree follows the caret (button "Link with Editor"). The server is embedded and runs on the Java that runs Eclipse. It stays one hour after the last FML file is closed,
since it loads the whole workspace when it starts (several seconds on a large one). The open file is analysed first, after a few seconds;
until then, completion proposes what the text allows.

## Installing

The Eclipse must already hold LSP4E and TM4E, as the packages for Java and for modeling do.

1. `Help > Install New Software... > Add...`, location `https://downloads.openflexo.org/FML-Eclipse/3.0-SNAPSHOT/update-site/`. Eclipse
   finds the later versions there (`Help > Check for Updates`). Without network: `Add... > Archive...` and the zip of
   `https://downloads.openflexo.org/FML-Eclipse/3.0-SNAPSHOT/`, or the one built locally in `site/target/`.
2. Check **FML (OpenFlexo)**, and the adapters of the technologies your units use: **FML JSON**, **FML CSV**, **FML XLSX**...
3. **Uncheck "Contact all update sites during install to find required software"** (bottom of the dialog).
4. On the next page, **Install Details**, only the items you checked must be listed. If other items are installed or updated, cancel.

**Why.** With all sites contacted, p2 may take newer versions of parts of the platform from the sites the Eclipse knows (for
instance those of the next release), and leave an Eclipse that does not start: this happened with a 2026-09 whose sites included
2026-12. With the site of this plug-in alone, the install adds one bundle per item and changes nothing else.

## Technology adapters

<!-- adapters:begin (written by scripts/make-adapters.js of openflexo-vscode) -->

| Feature | For the units that use |
|---|---|
| **FML JSON** | JSON documents |
| **FML CSV** | CSV files |
| **FML DocX** | Word documents |
| **FML OWL** | OWL ontologies |
| **FML B** | B machines |
| **FML Diagram** | OpenFlexo diagrams |
| **FML EMF** | EMF models |
| **FML Java** | Java sources |
| **FML JDBC** | relational databases |
| **FML Kafka** | Kafka servers |
| **FML Markdown** | Markdown documents |
| **FML MCP** | MCP servers |
| **FML ODT** | OpenDocument texts |
| **FML OPC UA** | OPC UA servers |
| **FML OSLC** | OSLC services |
| **FML PDF** | PDF documents |
| **FML PPTX** | PowerPoint presentations |
| **FML REST** | REST services |
| **FML Rhapsody** | Rhapsody projects |
| **FML XLSX** | Excel workbooks |
| **FML XML** | XML documents |

<!-- adapters:end -->

Without the adapter of a technology, the units that use it are reported with errors ("its technology adapter is not available"). An
adapter is added or removed by installing or uninstalling its feature. `Preferences > FML (OpenFlexo)` shows those in use; its group
"Development of OpenFlexo", empty in normal use, takes the folders of adapters built locally (the unzipped `lsp-bundle` of an adapter, with its `bundle.json`).

## Settings

A file last opened with "Open With > Generic Code Editor", or whose tab was left open by an earlier version, stays in that editor: choose
`Open With > FML Editor` once.

`Preferences > FML (OpenFlexo)`: the Java of the server, the options of its JVM, a server and technology adapters built locally. `Project > Restart the FML
language server` restarts it.

The colours are those of VS Code (Light+, or Dark+ when Eclipse is dark), for FML only: themes **FML Light** and **FML Dark**. Another
theme is chosen by a right click in the editor, `Switch to Theme...`, or in `Preferences > TextMate > Theme`.

## Current limits (`ECLIPSE-F-1`)

- A change made outside Eclipse (git, another program) is seen once the workspace is refreshed.

## Building

A Java 21 (Tycho). Maven is downloaded into `.tools/` by the scripts. The server and the adapters are taken from Artifactory, or from local
builds of the workspace:

    java scripts/Prepare.java                         # the last published server and adapters into the plug-ins
    scripts/build.sh                                  # mvn verify: update site in site/target, and tests in a real Eclipse (needs a display)

    ./gradlew :openflexo-core:fml-lsp:installDist     # from openflexo-dev
    ./gradlew :openflexo-json:json-ta:lspBundle       # the same for each adapter of adapters.properties
    java scripts/Prepare.java --from-local ..         # the local ones instead

The plug-in and the feature of each adapter, their places in `pom.xml` and `site/category.xml`, `adapters.properties` and the table above are
written by `scripts/make-adapters.js` of openflexo-vscode from its catalogue `adapters.json`: do not edit them. **To add an adapter**, follow
"Adding a technology adapter" in the README of openflexo-vscode.

The Jenkins job `openflexo-eclipse-3.0` runs `scripts/ci.sh`: the same steps from Artifactory and, with `PUBLISH`, the copy to
downloads.openflexo.org.
