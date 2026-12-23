package org.openflexo.eclipse.fml;

import org.eclipse.jface.preference.DirectoryFieldEditor;
import org.eclipse.jface.preference.FieldEditorPreferencePage;
import org.eclipse.jface.preference.PathEditor;
import org.eclipse.jface.preference.StringFieldEditor;
import org.eclipse.swt.SWT;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Group;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Table;
import org.eclipse.swt.widgets.TableColumn;
import org.eclipse.swt.widgets.TableItem;
import org.eclipse.ui.IWorkbench;
import org.eclipse.ui.IWorkbenchPreferencePage;
import org.openflexo.eclipse.fml.ServerClasspath.Distribution;

/**
 * Preferences > FML (OpenFlexo): the Java of the language server, the technology adapters in use, then what serves to develop OpenFlexo. A
 * change restarts the language server
 */
public class FMLPreferencePage extends FieldEditorPreferencePage implements IWorkbenchPreferencePage {

	private Table adapters;
	private Group adaptersInUse;
	private Group development;

	public FMLPreferencePage() {
		super(GRID);
		setPreferenceStore(FMLPreferences.store());
	}

	private Group createAdapters(Composite parent) {
		Group group = new Group(parent, SWT.NONE);
		group.setText("Technology adapters in use");
		group.setLayout(new GridLayout());
		adapters = new Table(group, SWT.BORDER | SWT.FULL_SELECTION);
		adapters.setHeaderVisible(true);
		for (String name : new String[] { "Adapter", "Version", "Origin" }) {
			new TableColumn(adapters, SWT.NONE).setText(name);
		}
		fillAdapters();
		GridData data = new GridData(SWT.FILL, SWT.TOP, true, false);
		data.heightHint = 7 * adapters.getItemHeight();
		// The path of a local adapter may be long: it must not widen the page
		data.widthHint = 400;
		adapters.setLayoutData(data);
		new Label(group, SWT.NONE).setText("Others are installed with Help > Install New Software...");
		return group;
	}

	private void fillAdapters() {
		adapters.removeAll();
		addAdapter("FML", "", "Language server");
		addAdapter("FML-RT", "", "Language server");
		for (Distribution adapter : TechnologyAdapters.find()) {
			addAdapter(adapter.name(), adapter.version(), TechnologyAdapters.isLocal(adapter) ? "Local: " + adapter.folder() : "Installed");
		}
		for (TableColumn column : adapters.getColumns()) {
			column.pack();
		}
	}

	private void addAdapter(String... texts) {
		TableItem item = new TableItem(adapters, SWT.NONE);
		for (int i = 0; i < texts.length; i++) {
			item.setText(i, texts[i] == null ? "" : texts[i]);
		}
	}

	@Override
	protected void createFieldEditors() {
		Composite parent = getFieldEditorParent();
		addField(new DirectoryFieldEditor(FMLPreferences.JAVA_HOME, "Java home (17 or later; empty: the Java of Eclipse):", parent));
		addField(new StringFieldEditor(FMLPreferences.VM_ARGUMENTS, "JVM options (for instance -Xmx2g):", parent));

		adaptersInUse = createAdapters(parent);

		development = new Group(parent, SWT.NONE);
		development.setText("Development of OpenFlexo");
		addField(new DirectoryFieldEditor(FMLPreferences.SERVER_FOLDER, "Local server (empty: the embedded one):", development));
		addField(new LocalAdaptersEditor(development));
	}

	@Override
	protected void adjustGridLayout() {
		super.adjustGridLayout();
		// The editors of the group span the same columns as the others
		int columns = ((GridLayout) getFieldEditorParent().getLayout()).numColumns;
		development.setLayout(new GridLayout(columns, false));
		for (Group group : new Group[] { adaptersInUse, development }) {
			GridData data = new GridData(SWT.FILL, SWT.TOP, true, false, columns, 1);
			data.verticalIndent = 15;
			group.setLayoutData(data);
		}
	}

	/** A list of folders whose order has no meaning */
	private static class LocalAdaptersEditor extends PathEditor {

		LocalAdaptersEditor(Composite parent) {
			super(FMLPreferences.ADAPTER_FOLDERS, "Additional technology adapters built locally (optional; folders holding a bundle.json):",
					"A folder holding the bundle.json of a technology adapter", parent);
		}

		@Override
		public Composite getButtonBoxControl(Composite parent) {
			Composite box = super.getButtonBoxControl(parent);
			for (Control button : new Control[] { getUpButton(), getDownButton() }) {
				button.setVisible(false);
				((GridData) button.getLayoutData()).exclude = true;
			}
			return box;
		}

		@Override
		protected void doFillIntoGrid(Composite parent, int numColumns) {
			super.doFillIntoGrid(parent, numColumns);
			((GridData) getList().getLayoutData()).heightHint = 3 * getList().getItemHeight();
		}
	}

	@Override
	public void init(IWorkbench workbench) {
	}

	@Override
	public boolean performOk() {
		String before = settings();
		boolean result = super.performOk();
		if (result && !before.equals(settings())) {
			// Apply leaves the page open
			fillAdapters();
			RestartServerHandler.restartServer();
		}
		return result;
	}

	private static String settings() {
		return FMLPreferences.get(FMLPreferences.JAVA_HOME) + "\n" + FMLPreferences.get(FMLPreferences.VM_ARGUMENTS) + "\n"
				+ FMLPreferences.get(FMLPreferences.SERVER_FOLDER) + "\n" + FMLPreferences.get(FMLPreferences.ADAPTER_FOLDERS);
	}
}
