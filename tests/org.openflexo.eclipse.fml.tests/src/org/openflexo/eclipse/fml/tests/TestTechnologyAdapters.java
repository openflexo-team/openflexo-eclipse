package org.openflexo.eclipse.fml.tests;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IFolder;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.preferences.IEclipsePreferences;
import org.eclipse.core.runtime.preferences.InstanceScope;
import org.eclipse.jface.preference.IPreferencePage;
import org.eclipse.jface.preference.PreferenceDialog;
import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.ImageData;
import org.eclipse.swt.graphics.ImageLoader;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Table;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.dialogs.PreferencesUtil;
import org.eclipse.ui.ide.IDE;
import org.junit.Test;
import org.openflexo.eclipse.fml.TechnologyAdapters;

/** The adapters of the plug-ins installed next to the FML one, and those of the preferences */
public class TestTechnologyAdapters {

	private static final String UNIT = "use org.openflexo.ta.json.JSONModelSlot as JSON;\n" //
			+ "use org.openflexo.ta.csv.CSVModelSlot as CSV;\n" //
			+ "use org.openflexo.technologyadapter.docx.DocXModelSlot as DOCX;\n" //
			+ "use org.openflexo.technologyadapter.owl.OWLModelSlot as OWL;\n" //
			+ "\n" //
			+ "import org.openflexo.ta.json.model.JSONDocument;\n" //
			+ "import org.openflexo.ta.csv.model.CSVDocument;\n" //
			+ "import org.openflexo.technologyadapter.docx.model.DocXDocument;\n" //
			+ "import org.openflexo.technologyadapter.owl.model.OWLOntology;\n" //
			+ "\n" //
			+ "@URI(\"http://openflexo.org/eclipse/test/Adapters.fml\")\n" //
			+ "@Version(\"0.1\")\n" //
			+ "model Adapters {\n" //
			+ "\tJSONDocument json with JSONModelSlot();\n" //
			+ "\tCSVDocument csv with CSVModelSlot();\n" //
			+ "\tDocXDocument docx with DocXModelSlot();\n" //
			+ "\tOWLOntology owl with OWLModelSlot();\n" //
			+ "\tStrin mistake;\n" //
			+ "}\n";
	private static final int MISTAKE_LINE = 18;

	@Test
	public void unitsThatUseTheAdaptersAreAnalysed() throws Exception {
		IProject project = ResourcesPlugin.getWorkspace().getRoot().getProject("adapters-test");
		project.create(null);
		project.open(null);
		IFile file = create(project, "Adapters", UNIT);
		// The same with an adapter that is never delivered (the template xx): its error shows that the others are what makes the difference
		IFile missing = create(project, "Missing", UNIT.replace("Adapters", "Missing").replace("ta.json.JSONModelSlot as JSON", "technologyadapter.xx.XXModelSlot as XX")
				.replace("import org.openflexo.ta.json.model.JSONDocument;", "import org.openflexo.technologyadapter.xx.model.XXText;")
				.replace("JSONDocument json with JSONModelSlot()", "XXText json with XXModelSlot()"));

		IDE.openEditor(PlatformUI.getWorkbench().getActiveWorkbenchWindow().getActivePage(), file);
		TestFMLEditor.waitFor("the error of the mistake", () -> TestFMLEditor.errorLines(file).contains(MISTAKE_LINE));
		assertEquals(Set.of(MISTAKE_LINE), new TreeSet<>(TestFMLEditor.errorLines(file)));

		IDE.openEditor(PlatformUI.getWorkbench().getActiveWorkbenchWindow().getActivePage(), missing);
		TestFMLEditor.waitFor("the error of the adapter that is not there", () -> TestFMLEditor.errorLines(missing).size() > 1);
	}

	private static IFile create(IProject project, String name, String text) throws Exception {
		IFolder folder = project.getFolder(name + ".fml");
		folder.create(true, true, null);
		IFile file = folder.getFile(name + ".fml");
		file.create(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)), true, null);
		return file;
	}

	@Test
	public void aLocalBundleReplacesTheOneOfAPlugin() throws Exception {
		Set<String> expected = deliveredAdapters();
		assertEquals(expected, adapters());
		Path local = Files.createTempDirectory("fml-adapter");
		Files.createDirectory(local.resolve("lib"));
		Files.createFile(local.resolve("lib/json.jar"));
		Files.writeString(local.resolve("bundle.json"), "{\"name\": \"json-ta\", \"version\": \"local\", \"jars\": [{\"file\": \"lib/json.jar\"}]}");
		IEclipsePreferences preferences = InstanceScope.INSTANCE.getNode("org.openflexo.eclipse.fml");
		preferences.put("adapterFolders", local + File.pathSeparator + local.resolve("not-there"));
		try {
			expected.remove("json-ta 3.0");
			expected.add("json-ta local");
			assertEquals(expected, adapters());
			Set<String> origins = preferencePageRows();
			assertTrue(origins.toString(), origins.contains("json-ta|Local: " + local));
			assertTrue(origins.toString(), origins.contains("owl-ta|Installed"));
		} finally {
			preferences.remove("adapterFolders");
			Files.delete(local.resolve("lib/json.jar"));
			Files.delete(local.resolve("lib"));
			Files.delete(local.resolve("bundle.json"));
			Files.delete(local);
		}
	}

	/** The preference page as the user opens it; its picture is written in the temporary folder, to look at */
	private static Set<String> preferencePageRows() {
		PreferenceDialog dialog = PreferencesUtil.createPreferenceDialogOn(PlatformUI.getWorkbench().getActiveWorkbenchWindow().getShell(),
				"org.openflexo.eclipse.fml.preferences", null, null);
		dialog.setBlockOnOpen(false);
		dialog.open();
		try {
			Control page = ((IPreferencePage) dialog.getSelectedPage()).getControl();
			long end = System.currentTimeMillis() + 500;
			while (System.currentTimeMillis() < end) {
				page.getDisplay().readAndDispatch();
			}
			Image image = new Image(page.getDisplay(), page.getSize().x, page.getSize().y);
			GC gc = new GC(image);
			page.print(gc);
			gc.dispose();
			ImageLoader loader = new ImageLoader();
			loader.data = new ImageData[] { image.getImageData() };
			loader.save(new File(System.getProperty("java.io.tmpdir"), "fml-preferences.png").getPath(), SWT.IMAGE_PNG);
			image.dispose();
			Set<String> rows = new TreeSet<>();
			collect((Composite) page.getParent(), rows);
			return rows;
		} finally {
			dialog.close();
		}
	}

	private static void collect(Composite parent, Set<String> rows) {
		for (Control child : parent.getChildren()) {
			if (child instanceof Table table) {
				Arrays.stream(table.getItems()).forEach(item -> rows.add(item.getText(0) + "|" + item.getText(2)));
			} else if (child instanceof Composite composite) {
				collect(composite, rows);
			}
		}
	}

	/** Every adapter of adapters.properties, at the root of the repository (the tests run in the folder of their project) */
	private static Set<String> deliveredAdapters() throws Exception {
		try (Stream<String> lines = Files.lines(Path.of("../../adapters.properties"))) {
			return lines.filter(line -> !line.isBlank() && !line.startsWith("#")).map(line -> line.substring(line.indexOf('/') + 1).trim() + " 3.0")
					.collect(Collectors.toCollection(TreeSet::new));
		}
	}

	private static Set<String> adapters() {
		return TechnologyAdapters.find().stream().map(a -> a.name() + " " + a.version().replaceFirst("-SNAPSHOT$", "").replaceFirst("^3\\.0.*", "3.0"))
				.collect(Collectors.toSet());
	}
}
