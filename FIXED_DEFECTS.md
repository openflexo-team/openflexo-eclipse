# Fixed defects — openflexo-eclipse

## Editor

### ECLIPSE-D-1 — The menus and the toolbar are not linked to the FML Editor  ·  `DONE`

**GitHub:** [openflexo-team/openflexo-eclipse#1](https://github.com/openflexo-team/openflexo-eclipse/issues/1)

**Symptom.** With the first version of the FML Editor (`ECLIPSE-F-5`, 2026-12-23), the Error Log says "Unable to create editor contributor:
org.openflexo.eclipse.fml.editor": the entries that Eclipse gives to a text editor in its menus and toolbar are missing.

**Cause.** The contributor class belongs to `org.eclipse.ui.editors`, which the plug-in does not require, and was declared without its
plug-in. Eclipse only logs it.

**Fix (2026-12-23).** The declaration names the plug-in of the class; the test of the editor checks the contributor.
