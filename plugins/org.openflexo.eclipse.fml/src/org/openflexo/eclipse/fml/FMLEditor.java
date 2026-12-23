package org.openflexo.eclipse.fml;

import org.eclipse.ui.internal.genericeditor.ExtensionBasedTextEditor;
import org.eclipse.ui.views.contentoutline.IContentOutlinePage;

/** The generic editor (a class internal to Eclipse), with the FML outline in the Outline view instead of the one of LSP4E */
public class FMLEditor extends ExtensionBasedTextEditor {

	private FMLOutlinePage outlinePage;

	@Override
	public <T> T getAdapter(Class<T> adapter) {
		if (IContentOutlinePage.class.equals(adapter)) {
			if (outlinePage == null || outlinePage.isDisposed()) {
				outlinePage = new FMLOutlinePage(this);
			}
			return adapter.cast(outlinePage);
		}
		return super.getAdapter(adapter);
	}
}
