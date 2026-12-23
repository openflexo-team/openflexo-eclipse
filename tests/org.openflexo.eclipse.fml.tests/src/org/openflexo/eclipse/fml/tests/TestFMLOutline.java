package org.openflexo.eclipse.fml.tests;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.openflexo.eclipse.fml.tests.TestFMLEditor.pause;
import static org.openflexo.eclipse.fml.tests.TestFMLEditor.pixels;
import static org.openflexo.eclipse.fml.tests.TestFMLEditor.waitFor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.eclipse.core.resources.IFile;
import org.eclipse.core.runtime.Platform;
import org.eclipse.jface.action.IContributionItem;
import org.eclipse.jface.action.ActionContributionItem;
import org.eclipse.jface.action.IAction;
import org.eclipse.jface.resource.ImageDescriptor;
import org.eclipse.jface.text.IDocument;
import org.eclipse.jface.text.ITextSelection;
import org.eclipse.jface.viewers.StructuredSelection;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.widgets.Tree;
import org.eclipse.swt.widgets.TreeItem;
import org.eclipse.ui.IEditorPart;
import org.eclipse.ui.IViewPart;
import org.eclipse.ui.IWorkbenchPage;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.ide.IDE;
import org.eclipse.ui.part.IPage;
import org.eclipse.ui.texteditor.ITextEditor;
import org.eclipse.ui.views.contentoutline.ContentOutline;
import org.eclipse.ui.views.contentoutline.IContentOutlinePage;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

/** The Outline view of an FML unit: the natures and the icons of OpenFlexo, and its links with the text */
public class TestFMLOutline {

	private static final String OUTLINE = "org.eclipse.ui.views.ContentOutline";

	private IWorkbenchPage page;
	private ContentOutline view;
	private ITextEditor editor;
	private IDocument document;

	@Before
	public void showOutline() throws Exception {
		page = PlatformUI.getWorkbench().getActiveWorkbenchWindow().getActivePage();
		view = (ContentOutline) page.showView(OUTLINE);
	}

	@After
	public void closeOutline() {
		page.closeAllEditors(false);
		page.hideView((IViewPart) view);
	}

	private static String text(String name) {
		return "@URI(\"http://openflexo.org/eclipse/test/" + name + ".fml\")\n@Version(\"0.1\")\nmodel " + name + " {\n" //
				+ "  int count;\n" //
				+ "  abstract concept Shape {\n" //
				+ "    String label;\n" //
				+ "    create::init(String aLabel) {\n      label = aLabel;\n    }\n" //
				+ "  }\n" //
				+ "  concept Square extends Shape {\n" //
				+ "    double side;\n" //
				+ "    public int scale(int factor) {\n      return factor;\n    }\n" //
				+ "  }\n" //
				+ "}\n";
	}

	private void open(String name) throws Exception {
		IFile file = TestFMLEditor.createUnit("outline-" + name.toLowerCase(), name, text(name));
		IEditorPart part = IDE.openEditor(page, file);
		editor = (ITextEditor) part;
		document = editor.getDocumentProvider().getDocument(editor.getEditorInput());
		waitFor("the outline", () -> find(name) != null && find("Square") != null);
	}

	private Tree tree() {
		IPage current = view.getCurrentPage();
		return current != null && current.getControl() instanceof Tree tree ? tree : null;
	}

	private TreeItem find(String start) {
		return tree() == null ? null : find(tree().getItems(), start);
	}

	private static TreeItem find(TreeItem[] items, String start) {
		for (TreeItem item : items) {
			if (item.getText().startsWith(start)) {
				return item;
			}
			TreeItem child = find(item.getItems(), start);
			if (child != null) {
				return child;
			}
		}
		return null;
	}

	private static void collect(TreeItem[] items, String indent, List<String> into) {
		for (TreeItem item : items) {
			into.add(indent + item.getText());
			collect(item.getItems(), indent + "  ", into);
		}
	}

	private List<String> texts() {
		List<String> texts = new ArrayList<>();
		collect(tree().getItems(), "", texts);
		return texts;
	}

	private void select(String start) {
		((IContentOutlinePage) view.getCurrentPage()).setSelection(new StructuredSelection(find(start).getData()));
	}

	private String selectedText() {
		return ((ITextSelection) editor.getSelectionProvider().getSelection()).getText();
	}

	private String selectedNode() {
		TreeItem[] selection = tree().getSelection();
		return selection.length == 0 ? null : selection[0].getText();
	}

	private void assertIcon(String expected, String node) {
		Image image = ImageDescriptor.createFromURL(Platform.getBundle("org.openflexo.eclipse.fml").getEntry("icons/fml/" + expected))
				.createImage();
		assertArrayEquals(node, pixels(image), pixels(find(node).getImage()));
		image.dispose();
	}

	@Test
	public void objectsHaveTheirNatureAndIcon() throws Exception {
		open("Natures");
		assertEquals(Arrays.asList("Natures", "  count : int", "  Shape", "    label : String", "    init(String aLabel)", "  Square",
				"    side : double", "    scale(int factor) : int"), texts());
		assertIcon("VirtualModel.png", "Natures");
		assertIcon("PrimitiveRole.Integer.png", "count");
		assertIcon("FlexoConcept-abstract.png", "Shape");
		assertIcon("PrimitiveRole.String.png", "label");
		assertIcon("CreationScheme.png", "init");
		assertIcon("FlexoConcept.png", "Square");
		assertIcon("PrimitiveRole.Double.png", "side");
		assertIcon("ActionScheme.png", "scale");
	}

	@Test
	public void selectionGoesToTheDeclarationAndCaretToTheNode() throws Exception {
		open("Links");
		select("Square");
		assertEquals("Square", selectedText());
		select("scale");
		assertEquals("public int scale(int factor)", selectedText());

		editor.selectAndReveal(document.get().indexOf("label = aLabel"), 0);
		waitFor("the node of the caret", () -> "init(String aLabel)".equals(selectedNode()));
		// The caret has not moved to the name of the declaration
		assertEquals(document.get().indexOf("label = aLabel"), ((ITextSelection) editor.getSelectionProvider().getSelection()).getOffset());

		IAction link = linkAction();
		assertTrue(link.isChecked());
		link.setChecked(false);
		link.run();
		try {
			editor.selectAndReveal(document.get().indexOf("double side"), 0);
			pause(1_500);
			assertEquals("init(String aLabel)", selectedNode());
		} finally {
			link.setChecked(true);
			link.run();
		}
		assertEquals("side : double", selectedNode());
	}

	private IAction linkAction() {
		for (IContributionItem item : view.getViewSite().getActionBars().getToolBarManager().getItems()) {
			// The items of a page are wrapped by the view
			IContributionItem inner = item instanceof org.eclipse.jface.action.SubContributionItem sub ? sub.getInnerItem() : item;
			if (inner instanceof ActionContributionItem action && action.getAction().getText().equals("Link with Editor")) {
				return action.getAction();
			}
		}
		throw new AssertionError("No action Link with Editor");
	}

	/** The outline follows the edits; it stays, and still leads to the declarations, while the text does not parse */
	@Test
	public void outlineFollowsTheText() throws Exception {
		open("Edits");
		find("Shape").setExpanded(false);

		document.replace(document.get().indexOf("double side"), 0, "boolean filled;\n    ");
		waitFor("the added property", () -> find("filled") != null);
		assertEquals("filled : boolean", find("filled").getText());
		assertFalse("the user had closed it", find("Shape").getExpanded());
		assertTrue(find("Square").getExpanded());

		// Broken before the declarations: their place in the text moves
		int start = document.get().indexOf("int count;");
		document.replace(start, 0, "concept {{ broken\n  ");
		pause(4_000);
		assertNotNull(find("scale"));
		select("scale");
		assertEquals("public int scale(int factor)", selectedText());
		assertEquals(document.get().indexOf("public int scale("), ((ITextSelection) editor.getSelectionProvider().getSelection()).getOffset());

		document.replace(start, "concept {{ broken\n  ".length(), "");
		document.replace(document.get().indexOf("boolean filled;\n"), "boolean filled;\n".length(), "");
		waitFor("the removed property to disappear", () -> find("filled") == null);
		assertNull(find("filled"));
		assertNotNull(find("side"));
	}

	/** What the user closed stays closed when the caret is in it: the closed node is selected */
	@Test
	public void closedNodeStaysClosedUnderTheCaret() throws Exception {
		open("Closed");
		editor.selectAndReveal(document.get().indexOf("label = aLabel"), 0);
		waitFor("the node of the caret", () -> "init(String aLabel)".equals(selectedNode()));
		find("Shape").setExpanded(false);

		document.replace(document.get().indexOf("double side"), 0, "boolean filled;\n    ");
		waitFor("the added property", () -> find("filled") != null);
		pause(500);
		assertFalse(find("Shape").getExpanded());
		editor.selectAndReveal(document.get().indexOf("double side"), 0);
		waitFor("the node of the caret", () -> "side : double".equals(selectedNode()));
		editor.selectAndReveal(document.get().indexOf("String label"), 0);
		waitFor("the closed node", () -> "Shape".equals(selectedNode()));
		assertFalse(find("Shape").getExpanded());
	}

	/** The button "Link with Editor" is one setting: every editor shows it */
	@Test
	public void linkIsTheSameForEveryEditor() throws Exception {
		open("First");
		ITextEditor first = editor;
		open("Second");
		waitFor("the second outline", () -> find("Second") != null);
		linkAction().setChecked(false);
		linkAction().run();
		try {
			page.activate(first);
			waitFor("the first outline", () -> find("First") != null);
			assertFalse(linkAction().isChecked());
		} finally {
			linkAction().setChecked(true);
			linkAction().run();
		}
		assertTrue(linkAction().isChecked());
	}

	/** A unit renamed under its editor (its file no longer has the name of its folder): it is no unit any more, its tree goes */
	@Test
	public void outlineOfAFormerNameGoes() throws Exception {
		open("Renamed");
		IFile file = ((org.eclipse.ui.IFileEditorInput) editor.getEditorInput()).getFile();
		file.move(file.getParent().getFullPath().append("Other.fml"), true, null);
		waitFor("the outline to go", () -> find("Square") == null);
		editor.selectAndReveal(5, 0);
		pause(1_000);
		assertNull(find("Square"));
	}

	/** The outline follows the text again after a restart of the server */
	@Test
	public void outlineFollowsAfterARestart() throws Exception {
		open("Restarted");
		PlatformUI.getWorkbench().getService(org.eclipse.ui.handlers.IHandlerService.class)
				.executeCommand("org.openflexo.eclipse.fml.restartServer", null);
		pause(3_000);
		document.replace(document.get().indexOf("double side"), 0, "boolean filled;\n    ");
		waitFor("the added property", () -> find("filled") != null);
	}

	/** A view closed then opened again, and an editor closed under the view */
	@Test
	public void viewIsOpenedAgain() throws Exception {
		open("Again");
		page.hideView((IViewPart) view);
		view = (ContentOutline) page.showView(OUTLINE);
		page.activate(editor);
		waitFor("the outline in the new view", () -> find("Square") != null);
		page.closeEditor(editor, false);
		waitFor("the outline to be closed", () -> find("Square") == null);
	}
}
