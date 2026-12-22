package org.openflexo.eclipse.fml;

import org.eclipse.jface.preference.DirectoryFieldEditor;
import org.eclipse.jface.preference.FieldEditorPreferencePage;
import org.eclipse.jface.preference.StringFieldEditor;
import org.eclipse.ui.IWorkbench;
import org.eclipse.ui.IWorkbenchPreferencePage;

/** Preferences > FML (OpenFlexo): a change restarts the language server */
public class FMLPreferencePage extends FieldEditorPreferencePage implements IWorkbenchPreferencePage {

	private boolean changed = false;

	public FMLPreferencePage() {
		super(GRID);
		setPreferenceStore(FMLPreferences.store());
		setDescription("The FML language server (Java 17 or later).");
	}

	@Override
	protected void createFieldEditors() {
		addField(new DirectoryFieldEditor(FMLPreferences.JAVA_HOME, "Java home (empty: the Java of Eclipse):", getFieldEditorParent()));
		addField(new StringFieldEditor(FMLPreferences.VM_ARGUMENTS, "JVM options (for instance -Xmx2g):", getFieldEditorParent()));
		addField(new DirectoryFieldEditor(FMLPreferences.SERVER_FOLDER, "Local server (empty: the embedded one):",
				getFieldEditorParent()));
	}

	@Override
	public void init(IWorkbench workbench) {
	}

	@Override
	public boolean performOk() {
		String before = settings();
		boolean result = super.performOk();
		if (result && !before.equals(settings())) {
			changed = true;
			RestartServerHandler.restartServer();
		}
		return result;
	}

	private static String settings() {
		return FMLPreferences.get(FMLPreferences.JAVA_HOME) + "\n" + FMLPreferences.get(FMLPreferences.VM_ARGUMENTS) + "\n"
				+ FMLPreferences.get(FMLPreferences.SERVER_FOLDER);
	}
}
