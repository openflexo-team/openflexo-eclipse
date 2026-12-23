package org.openflexo.eclipse.fml;

import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.eclipse.jface.preference.DirectoryFieldEditor;
import org.eclipse.jface.preference.FieldEditorPreferencePage;
import org.eclipse.jface.preference.PathEditor;
import org.eclipse.jface.preference.StringFieldEditor;
import org.eclipse.swt.SWT;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Label;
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
		addField(new PathEditor(FMLPreferences.ADAPTER_FOLDERS, "Local technology adapters (folders holding a bundle.json):",
				"A folder holding the bundle.json of a technology adapter", getFieldEditorParent()));
	}

	@Override
	protected Control createContents(Composite parent) {
		Control contents = super.createContents(parent);
		Label adapters = new Label(parent, SWT.WRAP);
		adapters.setText("Technology adapters in use: " + Stream.concat(Stream.of("FML", "FML-RT"),
				TechnologyAdapters.find().stream().map(adapter -> adapter.name() + " " + adapter.version())).collect(Collectors.joining(", ")));
		adapters.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false));
		return contents;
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
				+ FMLPreferences.get(FMLPreferences.SERVER_FOLDER) + "\n" + FMLPreferences.get(FMLPreferences.ADAPTER_FOLDERS);
	}
}
