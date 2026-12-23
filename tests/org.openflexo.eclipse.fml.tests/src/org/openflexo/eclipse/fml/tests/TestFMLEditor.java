package org.openflexo.eclipse.fml.tests;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.function.BooleanSupplier;

import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IFolder;
import org.eclipse.core.resources.IMarker;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IResource;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.Platform;
import org.eclipse.jface.resource.ImageDescriptor;
import org.eclipse.jface.text.IDocument;
import org.eclipse.jface.text.ITextViewer;
import org.eclipse.jface.text.TextAttribute;
import org.eclipse.jface.text.contentassist.ICompletionProposal;
import org.eclipse.lsp4e.operations.completion.LSContentAssistProcessor;
import org.eclipse.swt.custom.StyleRange;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.ImageData;
import org.eclipse.swt.graphics.RGB;
import org.eclipse.swt.widgets.Display;
import org.eclipse.tm4e.ui.TMUIPlugin;
import org.eclipse.tm4e.ui.themes.ITheme;
import org.eclipse.tm4e.ui.themes.IThemeManager;
import org.eclipse.ui.IEditorDescriptor;
import org.eclipse.ui.IEditorPart;
import org.eclipse.ui.IEditorRegistry;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.contexts.IContextService;
import org.eclipse.ui.ide.IDE;
import org.eclipse.ui.model.IWorkbenchAdapter;
import org.eclipse.ui.texteditor.ITextEditor;
import org.junit.Test;

/** Opens an FML unit in the editor, against the embedded language server: diagnostics, colouring, completion */
public class TestFMLEditor {

	private static final String EDITOR_ID = "org.openflexo.eclipse.fml.editor";
	private static final String GENERIC_EDITOR_ID = "org.eclipse.ui.genericeditor.GenericEditor";

	private static final String UNIT = "@URI(\"http://openflexo.org/eclipse/test/Broken.fml\")\n" //
			+ "@Version(\"0.1\")\n" //
			+ "model Broken {\n" //
			+ "\tint count;\n" //
			+ "\tStrin name;\n" //
			+ "}\n";

	@Test
	public void editorIsBackedByTheLanguageServer() throws Exception {
		IProject project = ResourcesPlugin.getWorkspace().getRoot().getProject("fml-test");
		project.create(null);
		project.open(null);
		IFolder folder = project.getFolder("Broken.fml");
		folder.create(true, true, null);
		IFile file = folder.getFile("Broken.fml");
		file.create(new ByteArrayInputStream(UNIT.getBytes(StandardCharsets.UTF_8)), true, null);

		IEditorPart editor = IDE.openEditor(PlatformUI.getWorkbench().getActiveWorkbenchWindow().getActivePage(), file);
		assertEquals(EDITOR_ID, editor.getSite().getId());
		assertEquals("FML Editor", editor.getSite().getRegisteredName());
		// What links the menus and the toolbar to the editor: Eclipse only logs that it cannot be loaded
		assertEquals("org.eclipse.ui.editors.text.TextEditorActionContributor",
				editor.getEditorSite().getActionBarContributor().getClass().getName());
		// The FML icon on the tab, and on the file as the explorers ask for it
		assertArrayEquals(pixels(icon("fml.png").createImage()), pixels(editor.getTitleImage()));
		assertArrayEquals(pixels(icon("fml.png").createImage()), pixels(file.getAdapter(IWorkbenchAdapter.class).getImageDescriptor(file).createImage()));
		// The keys of the generic editor, those of LSP4E among them
		assertTrue(PlatformUI.getWorkbench().getService(IContextService.class).getActiveContextIds()
				.contains("org.eclipse.ui.genericeditor.genericEditorContext"));

		// Diagnostics of the server, as markers on the file
		waitFor("the error on line 5", () -> errorLines(file).contains(5));

		ITextViewer viewer = editor.getAdapter(ITextViewer.class);

		// Colouring of TM4E: the keyword "model" is styled
		int model = UNIT.indexOf("model");
		waitFor("the colouring of 'model'", () -> {
			StyleRange style = viewer.getTextWidget().getStyleRangeAtOffset(model);
			return style != null && style.foreground != null && (style.foreground.getRGB().equals(new RGB(0, 0, 255))
					|| style.foreground.getRGB().equals(new RGB(86, 156, 214)));
		});

		// Completion of the server
		IDocument document = ((ITextEditor) editor).getDocumentProvider().getDocument(editor.getEditorInput());
		int offset = UNIT.indexOf("\tStrin");
		ICompletionProposal[] proposals = new LSContentAssistProcessor().computeCompletionProposals(viewer, offset);
		assertTrue("No proposal", proposals != null && proposals.length > 0);
		assertTrue("'concept' is not proposed in " + Arrays.toString(Arrays.stream(proposals).map(p -> p.getDisplayString()).toArray()),
				Arrays.stream(proposals).anyMatch(p -> p.getDisplayString().contains("concept")));
		assertTrue(document.get().startsWith("@URI"));
	}

	/** The keywords of FML in the qualified name of an import are names, and the annotations have a colour of their own */
	@Test
	public void namesOfImportsAreNotColoured() throws Exception {
		String text = "import org.openflexo.ta.json.model.JSONDocument;\nuse org.openflexo.model.in.Slot as S;\n\n@Version(\"0.1\")\nmodel Colours {\n}\n";
		IFile file = createUnit("colours", "Colours", text);
		IEditorPart editor = IDE.openEditor(PlatformUI.getWorkbench().getActiveWorkbenchWindow().getActivePage(), file);
		ITextViewer viewer = editor.getAdapter(ITextViewer.class);
		waitFor("the colouring", () -> colour(viewer, text.lastIndexOf("model")) != null
				&& !colour(viewer, text.lastIndexOf("model")).equals(colour(viewer, text.indexOf("Colours"))));

		RGB keyword = colour(viewer, text.lastIndexOf("model"));
		RGB name = colour(viewer, text.indexOf("Colours"));
		assertEquals(keyword, colour(viewer, text.indexOf("import")));
		assertEquals(keyword, colour(viewer, text.indexOf("use ")));
		assertEquals(keyword, colour(viewer, text.indexOf("as S")));
		assertEquals(name, colour(viewer, text.indexOf("model.JSON")));
		assertEquals(name, colour(viewer, text.indexOf("model.in")));
		assertEquals(name, colour(viewer, text.indexOf("in.Slot")));
		RGB annotation = colour(viewer, text.indexOf("@Version"));
		assertNotEquals(keyword, annotation);
		assertNotEquals(name, annotation);
	}

	private static RGB colour(ITextViewer viewer, int offset) {
		StyleRange style = viewer.getTextWidget().getStyleRangeAtOffset(offset);
		return style == null || style.foreground == null ? viewer.getTextWidget().getForeground().getRGB() : style.foreground.getRGB();
	}

	private static ImageDescriptor icon(String name) {
		return ImageDescriptor.createFromURL(Platform.getBundle("org.openflexo.eclipse.fml").getEntry("icons/" + name));
	}

	/** Of an image as drawn, not of its file: the system may change the colours */
	private static int[] pixels(Image image) {
		ImageData data = image.getImageData();
		int[] pixels = new int[data.width * data.height];
		for (int i = 0; i < pixels.length; i++) {
			int x = i % data.width;
			int y = i / data.width;
			// A transparent pixel has no colour
			RGB rgb = data.palette.getRGB(data.getPixel(x, y));
			pixels[i] = data.getAlpha(x, y) == 0 ? -1 : rgb.red << 16 | rgb.green << 8 | rgb.blue;
		}
		return pixels;
	}

	/** FML opens in its own editor, with its icon; the generic editor stays available and keeps the other text files */
	@Test
	public void fmlHasItsEditor() {
		IEditorRegistry editors = PlatformUI.getWorkbench().getEditorRegistry();
		IEditorDescriptor fml = editors.findEditor(EDITOR_ID);
		assertEquals(EDITOR_ID, editors.getDefaultEditor("Foo.fml").getId());
		assertTrue(Arrays.stream(editors.getEditors("Foo.fml")).anyMatch(e -> e.getId().equals(GENERIC_EDITOR_ID)));
		assertNotEquals(EDITOR_ID, editors.getDefaultEditor("Foo.txt").getId());
		assertNotNull("the icon is not found", fml.getImageDescriptor().getImageData(100));
		assertEquals(16, fml.getImageDescriptor().getImageData(100).width);
		assertEquals(32, fml.getImageDescriptor().getImageData(200).width);
	}

	/** FML has the colours of VS Code, without a setting, and the other languages keep theirs */
	@Test
	public void coloursAreThoseOfVSCode() {
		String[] scopes = { "keyword.other.fml", "storage.type.primitive.fml", "string.quoted.double.fml", "constant.character.escape.fml",
				"comment.block.fml", "constant.numeric.fml", "constant.language.fml", "entity.name.function.decorator.fml" };
		RGB[] light = { new RGB(0, 0, 255), new RGB(0, 0, 255), new RGB(163, 21, 21), new RGB(238, 0, 0), new RGB(0, 128, 0),
				new RGB(9, 134, 88), new RGB(0, 0, 255), new RGB(121, 94, 38) };
		RGB[] dark = { new RGB(86, 156, 214), new RGB(86, 156, 214), new RGB(206, 145, 120), new RGB(215, 186, 125),
				new RGB(106, 153, 85), new RGB(181, 206, 168), new RGB(86, 156, 214), new RGB(220, 220, 170) };
		IThemeManager themes = TMUIPlugin.getThemeManager();
		for (int i = 0; i < scopes.length; i++) {
			assertEquals(scopes[i], light[i], colour(themes.getThemeForScope("source.fml", false), scopes[i]));
			assertEquals(scopes[i], dark[i], colour(themes.getThemeForScope("source.fml", true), scopes[i]));
		}
		assertEquals(themes.getDefaultTheme(false).getId(), themes.getThemeForScope("source.other", false).getId());
	}

	private static RGB colour(ITheme theme, String scope) {
		return ((TextAttribute) theme.getToken(scope).getData()).getForeground().getRGB();
	}

	private static final String B_URI = "http://openflexo.org/eclipse/test/B.fml";

	private static final String A = "use org.openflexo.foundation.fml.rt.FMLRTModelSlot as FMLRT;\n\nimport [\"" + B_URI + "\"];\n\n"
			+ "@URI(\"http://openflexo.org/eclipse/test/A.fml\")\n@Version(\"0.1\")\nmodel A {\n  Item item with ConceptInstance();\n}\n";

	private static final String B = "@URI(\"" + B_URI + "\")\n@Version(\"0.1\")\nmodel B {\n  concept Item {\n  }\n}\n";

	/**
	 * A project created once the server runs is a resource center (CORE-F-44), and the unit it brings, never opened, is seen by the unit
	 * that imports it
	 */
	@Test
	public void unitOfAProjectCreatedLaterIsSeen() throws Exception {
		IFile a = createUnit("project-a", "A", A);
		IDE.openEditor(PlatformUI.getWorkbench().getActiveWorkbenchWindow().getActivePage(), a);
		waitFor("the errors of the missing import", () -> !errorLines(a).isEmpty());

		// The project first, empty, then its unit once the server has added the folder: only the file event of the plug-in shows it
		IProject later = ResourcesPlugin.getWorkspace().getRoot().getProject("project-b");
		later.create(null);
		later.open(null);
		pause(5_000);
		IFile b = createUnit("project-b", "B", B);
		waitFor("the errors to disappear", () -> errorLines(a).isEmpty() && !hasMarker(a, "should have a type"));

		// B changed without its editor, as by git: the plug-in tells the server. A type that does not resolve any more is a warning
		b.setContents(new ByteArrayInputStream(B.replace("concept Item", "concept Other").getBytes(StandardCharsets.UTF_8)), true, false,
				null);
		waitFor("the unresolved type of the renamed concept", () -> hasMarker(a, "should have a type"));
	}

	private static IFile createUnit(String projectName, String name, String text) throws Exception {
		IProject project = ResourcesPlugin.getWorkspace().getRoot().getProject(projectName);
		if (!project.exists()) {
			project.create(null);
			project.open(null);
		}
		IFolder folder = project.getFolder(name + ".fml");
		folder.create(true, true, null);
		IFile file = folder.getFile(name + ".fml");
		file.create(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)), true, null);
		return file;
	}

	private static boolean hasMarker(IFile file, String message) {
		try {
			return Arrays.stream(file.findMarkers(IMarker.PROBLEM, true, IResource.DEPTH_ZERO))
					.anyMatch(m -> m.getAttribute(IMarker.MESSAGE, "").contains(message));
		} catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}

	static java.util.List<Integer> errorLines(IFile file) {
		try {
			return Arrays.stream(file.findMarkers(IMarker.PROBLEM, true, IResource.DEPTH_ZERO))
					.filter(m -> m.getAttribute(IMarker.SEVERITY, -1) == IMarker.SEVERITY_ERROR)
					.map(m -> m.getAttribute(IMarker.LINE_NUMBER, -1)).collect(java.util.stream.Collectors.toList());
		} catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}

	private static void pause(long milliseconds) {
		long end = System.currentTimeMillis() + milliseconds;
		waitFor("the end of a pause", () -> System.currentTimeMillis() > end);
	}

	/** Runs the user interface until the condition holds */
	static void waitFor(String what, BooleanSupplier condition) {
		long end = System.currentTimeMillis() + 90_000;
		Display display = Display.getCurrent();
		while (!condition.getAsBoolean()) {
			if (System.currentTimeMillis() > end) {
				fail("Timed out waiting for " + what);
			}
			if (!display.readAndDispatch()) {
				try {
					Thread.sleep(50);
				} catch (InterruptedException e) {
					throw new IllegalStateException(e);
				}
			}
		}
	}
}
