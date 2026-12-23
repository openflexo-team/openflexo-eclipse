package org.openflexo.eclipse.fml;

import java.net.URI;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import org.eclipse.core.runtime.ILog;
import org.eclipse.jface.action.Action;
import org.eclipse.jface.action.IAction;
import org.eclipse.jface.action.IToolBarManager;
import org.eclipse.jface.preference.IPreferenceStore;
import org.eclipse.jface.resource.ImageDescriptor;
import org.eclipse.jface.resource.JFaceResources;
import org.eclipse.jface.resource.LocalResourceManager;
import org.eclipse.jface.text.BadLocationException;
import org.eclipse.jface.text.BadPositionCategoryException;
import org.eclipse.jface.text.DefaultPositionUpdater;
import org.eclipse.jface.text.IDocument;
import org.eclipse.jface.text.IDocumentExtension4;
import org.eclipse.jface.text.IPositionUpdater;
import org.eclipse.jface.text.ITextSelection;
import org.eclipse.jface.util.IPropertyChangeListener;
import org.eclipse.jface.util.PropertyChangeEvent;
import org.eclipse.jface.viewers.ColumnViewerToolTipSupport;
import org.eclipse.jface.viewers.DelegatingStyledCellLabelProvider;
import org.eclipse.jface.viewers.DelegatingStyledCellLabelProvider.IStyledLabelProvider;
import org.eclipse.jface.viewers.ISelectionChangedListener;
import org.eclipse.jface.viewers.IPostSelectionProvider;
import org.eclipse.jface.viewers.ITreeContentProvider;
import org.eclipse.jface.viewers.LabelProvider;
import org.eclipse.jface.viewers.SelectionChangedEvent;
import org.eclipse.jface.viewers.StructuredSelection;
import org.eclipse.jface.viewers.StyledString;
import org.eclipse.jface.viewers.TreeViewer;
import org.eclipse.lsp4e.LSPEclipseUtils;
import org.eclipse.lsp4e.LanguageServers;
import org.eclipse.lsp4j.TextDocumentIdentifier;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Display;
import org.eclipse.ui.IEditorPart;
import org.eclipse.ui.IPropertyListener;
import org.eclipse.ui.ISharedImages;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.texteditor.ITextEditor;
import org.eclipse.ui.views.contentoutline.ContentOutlinePage;

/**
 * The unit of an FML editor in the Outline view (ECLIPSE-F-4): its objects with their OpenFlexo nature and icon, as the server gives them after
 * each analysis. While the text does not parse, the last outline stays, its nodes following the text. A selection goes to
 * the name of the declaration; with "Link with Editor", the node of the caret is selected.
 */
class FMLOutlinePage extends ContentOutlinePage {

	private final ITextEditor editor;
	/** The category of the positions of the nodes in the document: one per page */
	private final String category = FMLOutlinePage.class.getName() + "." + System.identityHashCode(this);
	private final IPositionUpdater positionUpdater = new DefaultPositionUpdater(category);
	private final Consumer<URI> analysed = this::analysed;
	private final ISelectionChangedListener caretListener = event -> selectNodeOfCaret();
	/** The file of the editor has another name or place: another document */
	private final IPropertyListener inputListener = (source, property) -> {
		if (property == IEditorPart.PROP_INPUT) {
			refresh();
		}
	};

	private Display display;
	private IDocument document;
	private List<OutlineNode> nodes = List.of();
	/** The number of the last request: the answers to the former ones are left */
	private int request;
	/** The page selects a node itself: the editor must not move */
	private boolean selecting;
	private boolean disposed;

	FMLOutlinePage(ITextEditor editor) {
		this.editor = editor;
	}

	boolean isDisposed() {
		return disposed;
	}

	@Override
	public void createControl(Composite parent) {
		super.createControl(parent);
		display = parent.getDisplay();
		TreeViewer viewer = getTreeViewer();
		viewer.setContentProvider(new Content());
		viewer.setLabelProvider(new Labels(new LocalResourceManager(JFaceResources.getResources(), viewer.getControl())));
		ColumnViewerToolTipSupport.enableFor(viewer);
		viewer.setInput(this);
		viewer.addPostSelectionChangedListener(this::goToDeclaration);
		viewer.addDoubleClickListener(event -> editor.getSite().getPage().activate(editor));
		if (editor.getSelectionProvider() instanceof IPostSelectionProvider provider) {
			provider.addPostSelectionChangedListener(caretListener);
		}
		IToolBarManager toolBar = getSite().getActionBars().getToolBarManager();
		LinkAction link = new LinkAction();
		toolBar.add(link);
		getSite().getActionBars().updateActionBars();
		// The other pages have the same button
		FMLPreferences.store().addPropertyChangeListener(link);
		viewer.getControl().addDisposeListener(event -> FMLPreferences.store().removePropertyChangeListener(link));
		editor.addPropertyListener(inputListener);
		FMLLanguageServerConnection.addAnalysisListener(analysed);
		refresh();
	}

	@Override
	public void dispose() {
		disposed = true;
		FMLLanguageServerConnection.removeAnalysisListener(analysed);
		editor.removePropertyListener(inputListener);
		if (editor.getSelectionProvider() instanceof IPostSelectionProvider provider) {
			provider.removePostSelectionChangedListener(caretListener);
		}
		detach();
		super.dispose();
	}

	/** Called in a thread of the connection: the server has analysed a unit */
	private void analysed(URI uri) {
		display.asyncExec(() -> {
			if (!disposed) {
				URI edited = LSPEclipseUtils.toUri(editor.getEditorInput());
				// The server may write file:/ where Eclipse writes file:///
				if (edited != null && edited.getPath().equals(uri.getPath())) {
					refresh();
				}
			}
		});
	}

	private void refresh() {
		IDocument current = currentDocument();
		if (document != null && document != current) {
			// The nodes lead to places of the former document
			detach();
			nodes = List.of();
			getTreeViewer().refresh();
		}
		URI uri = LSPEclipseUtils.toUri(editor.getEditorInput());
		if (current == null || uri == null) {
			return;
		}
		int number = ++request;
		long text = modificationStamp(current);
		LanguageServers.forDocument(current).computeFirst(server -> server instanceof FMLServer fml
				? fml.outline(new TextDocumentIdentifier(uri.toString()))
				: CompletableFuture.completedFuture(null)).whenComplete((answer, failure) -> {
					if (failure != null) {
						ILog.of(FMLOutlinePage.class).warn("No outline of " + uri, failure);
					} else if (answer.isPresent()) {
						display.asyncExec(() -> {
							// A text changed since the request is analysed again: another request follows
							if (!disposed && number == request && text == modificationStamp(current)) {
								show(answer.get(), current);
							}
						});
					}
				});
	}

	private IDocument currentDocument() {
		return editor.getDocumentProvider() == null ? null : editor.getDocumentProvider().getDocument(editor.getEditorInput());
	}

	private static long modificationStamp(IDocument document) {
		return document instanceof IDocumentExtension4 extension ? extension.getModificationStamp() : 0;
	}

	private void show(List<OutlineNode> outline, IDocument newDocument) {
		TreeViewer viewer = getTreeViewer();
		Set<OutlineNode> collapsed = new HashSet<>();
		collectCollapsed(nodes, viewer, collapsed);
		detach();
		document = newDocument;
		document.addPositionCategory(category);
		document.addPositionUpdater(positionUpdater);
		try {
			OutlineNode.attach(outline, document, category);
		} catch (BadLocationException | BadPositionCategoryException e) {
			ILog.of(FMLOutlinePage.class).error("The outline does not match the text", e);
			return;
		}
		viewer.getControl().setRedraw(false);
		selecting = true;
		try {
			nodes = outline;
			viewer.refresh();
			// All open, but what the user closed
			expand(nodes, viewer, collapsed);
		} finally {
			selecting = false;
			viewer.getControl().setRedraw(true);
		}
		// Not under the hands of the user, whose choice in the tree reaches the editor a little later
		if (!viewer.getControl().isFocusControl()) {
			selectNodeOfCaret();
		}
	}

	private static void collectCollapsed(List<OutlineNode> nodes, TreeViewer viewer, Set<OutlineNode> collapsed) {
		for (OutlineNode node : nodes) {
			if (!node.children().isEmpty()) {
				if (!viewer.getExpandedState(node)) {
					collapsed.add(node);
				}
				collectCollapsed(node.children(), viewer, collapsed);
			}
		}
	}

	private static void expand(List<OutlineNode> nodes, TreeViewer viewer, Set<OutlineNode> collapsed) {
		for (OutlineNode node : nodes) {
			if (!node.children().isEmpty()) {
				// The children first: a node closed by the user keeps the state of what it holds
				viewer.setExpandedState(node, true);
				expand(node.children(), viewer, collapsed);
				if (collapsed.contains(node)) {
					viewer.setExpandedState(node, false);
				}
			}
		}
	}

	private void detach() {
		if (document != null && document.containsPositionCategory(category)) {
			document.removePositionUpdater(positionUpdater);
			try {
				document.removePositionCategory(category);
			} catch (BadPositionCategoryException e) {
				throw new IllegalStateException(e);
			}
		}
		document = null;
	}

	private void goToDeclaration(SelectionChangedEvent event) {
		if (!selecting && document == currentDocument() && event.getStructuredSelection().getFirstElement() instanceof OutlineNode node && !node.nameExtent.isDeleted()) {
			editor.selectAndReveal(node.nameExtent.getOffset(), node.nameExtent.getLength());
		}
	}

	/** Selects the node of the caret, or the closed one that holds it: a selection would open what the user closed */
	private void selectNodeOfCaret() {
		if (disposed || document != currentDocument() || !isLinked() || !(editor.getSelectionProvider().getSelection() instanceof ITextSelection caret)) {
			return;
		}
		OutlineNode node = OutlineNode.at(nodes, caret.getOffset());
		for (OutlineNode holder = node == null ? null : node.parent; holder != null; holder = holder.parent) {
			if (!getTreeViewer().getExpandedState(holder)) {
				node = holder;
			}
		}
		if (node == null || node.equals(getTreeViewer().getStructuredSelection().getFirstElement())) {
			return;
		}
		selecting = true;
		try {
			getTreeViewer().setSelection(new StructuredSelection(node), true);
		} finally {
			selecting = false;
		}
	}

	private static boolean isLinked() {
		IPreferenceStore store = FMLPreferences.store();
		store.setDefault(FMLPreferences.LINK_OUTLINE, true);
		return store.getBoolean(FMLPreferences.LINK_OUTLINE);
	}

	private class LinkAction extends Action implements IPropertyChangeListener {

		LinkAction() {
			super("Link with Editor", IAction.AS_CHECK_BOX);
			setToolTipText("Link with Editor");
			setImageDescriptor(PlatformUI.getWorkbench().getSharedImages().getImageDescriptor(ISharedImages.IMG_ELCL_SYNCED));
			setChecked(isLinked());
		}

		@Override
		public void run() {
			FMLPreferences.store().setValue(FMLPreferences.LINK_OUTLINE, isChecked());
		}

		@Override
		public void propertyChange(PropertyChangeEvent event) {
			if (event.getProperty().equals(FMLPreferences.LINK_OUTLINE)) {
				setChecked(isLinked());
				selectNodeOfCaret();
			}
		}
	}

	private class Content implements ITreeContentProvider {

		@Override
		public Object[] getElements(Object input) {
			return nodes.toArray();
		}

		@Override
		public Object[] getChildren(Object element) {
			return ((OutlineNode) element).children().toArray();
		}

		@Override
		public Object getParent(Object element) {
			return ((OutlineNode) element).parent;
		}

		@Override
		public boolean hasChildren(Object element) {
			return !((OutlineNode) element).children().isEmpty();
		}
	}

	private static class Labels extends DelegatingStyledCellLabelProvider {

		Labels(LocalResourceManager images) {
			super(new Styles(images));
		}

		@Override
		public String getToolTipText(Object element) {
			return ((OutlineNode) element).toolTip();
		}
	}

	private static class Styles extends LabelProvider implements IStyledLabelProvider {

		/** Its images are freed with the control of the tree */
		private final LocalResourceManager images;

		Styles(LocalResourceManager images) {
			this.images = images;
		}

		@Override
		public StyledString getStyledText(Object element) {
			OutlineNode node = (OutlineNode) element;
			return new StyledString(node.name).append(node.description(), StyledString.DECORATIONS_STYLER);
		}

		@Override
		public Image getImage(Object element) {
			return images.get(ImageDescriptor.createFromURL(FMLOutlinePage.class.getResource("/" + ((OutlineNode) element).icon())));
		}
	}
}
