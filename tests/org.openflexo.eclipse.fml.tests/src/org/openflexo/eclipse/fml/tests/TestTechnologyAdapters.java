package org.openflexo.eclipse.fml.tests;

import static org.junit.Assert.assertEquals;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IFolder;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.preferences.IEclipsePreferences;
import org.eclipse.core.runtime.preferences.InstanceScope;
import org.eclipse.ui.PlatformUI;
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
		// The same with an adapter that is not there: its error shows that the four others are what makes the difference
		IFile missing = create(project, "Missing", UNIT.replace("Adapters", "Missing").replace("ta.json.JSONModelSlot as JSON", "technologyadapter.excel.ExcelModelSlot as XLS")
				.replace("import org.openflexo.ta.json.model.JSONDocument;", "import org.openflexo.technologyadapter.excel.model.ExcelWorkbook;")
				.replace("JSONDocument json with JSONModelSlot()", "ExcelWorkbook json with ExcelModelSlot()"));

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
		assertEquals(Set.of("json-ta 3.0", "csv-ta 3.0", "docx-ta 3.0", "owl-ta 3.0"), adapters());
		Path local = Files.createTempDirectory("fml-adapter");
		Files.createDirectory(local.resolve("lib"));
		Files.createFile(local.resolve("lib/json.jar"));
		Files.writeString(local.resolve("bundle.json"), "{\"name\": \"json-ta\", \"version\": \"local\", \"jars\": [{\"file\": \"lib/json.jar\"}]}");
		IEclipsePreferences preferences = InstanceScope.INSTANCE.getNode("org.openflexo.eclipse.fml");
		preferences.put("adapterFolders", local + File.pathSeparator + local.resolve("not-there"));
		try {
			assertEquals(Set.of("json-ta local", "csv-ta 3.0", "docx-ta 3.0", "owl-ta 3.0"), adapters());
		} finally {
			preferences.remove("adapterFolders");
			Files.delete(local.resolve("lib/json.jar"));
			Files.delete(local.resolve("lib"));
			Files.delete(local.resolve("bundle.json"));
			Files.delete(local);
		}
	}

	private static Set<String> adapters() {
		return TechnologyAdapters.find().stream().map(a -> a.name() + " " + a.version().replaceFirst("-SNAPSHOT$", "").replaceFirst("^3\\.0.*", "3.0"))
				.collect(Collectors.toSet());
	}
}
