package org.openflexo.eclipse.fml;

import java.util.ArrayList;
import java.util.List;

import org.eclipse.core.resources.IResource;
import org.eclipse.core.resources.IResourceChangeEvent;
import org.eclipse.core.resources.IResourceChangeListener;
import org.eclipse.core.resources.IResourceDelta;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.ILog;
import org.eclipse.lsp4e.LanguageServerWrapper;
import org.eclipse.lsp4e.LanguageServiceAccessor;
import org.eclipse.lsp4j.DidChangeWatchedFilesParams;
import org.eclipse.lsp4j.FileChangeType;
import org.eclipse.lsp4j.FileEvent;

/**
 * Tells the server the FML units created, changed or deleted in the workspace: LSP4E does not register the file watching the server asks
 * for. A change made outside Eclipse is seen once the workspace is refreshed.
 */
class FMLFileChanges implements IResourceChangeListener {

	@Override
	public void resourceChanged(IResourceChangeEvent event) {
		if (event.getDelta() == null) {
			return;
		}
		for (IResourceDelta projectDelta : event.getDelta().getAffectedChildren()) {
			List<FileEvent> changes = new ArrayList<>();
			try {
				projectDelta.accept(delta -> visit(delta, changes));
			} catch (CoreException e) {
				ILog.of(FMLFileChanges.class).log(e.getStatus());
			}
			if (!changes.isEmpty()) {
				send(new DidChangeWatchedFilesParams(changes));
			}
		}
	}

	private static boolean visit(IResourceDelta delta, List<FileEvent> changes) {
		IResource resource = delta.getResource();
		// The output folders are derived: their copies are not units
		if (resource.isDerived()) {
			return false;
		}
		// The unit is the file Foo.fml of the directory Foo.fml
		if (resource.getType() == IResource.FILE && resource.getName().endsWith(".fml")
				&& resource.getName().equals(resource.getParent().getName()) && resource.getLocation() != null) {
			FileChangeType type = type(delta);
			if (type != null) {
				changes.add(new FileEvent(resource.getLocation().toFile().toURI().toString(), type));
			}
		}
		return true;
	}

	private static FileChangeType type(IResourceDelta delta) {
		switch (delta.getKind()) {
			case IResourceDelta.ADDED:
				return FileChangeType.Created;
			case IResourceDelta.REMOVED:
				return FileChangeType.Deleted;
			case IResourceDelta.CHANGED:
				return (delta.getFlags() & (IResourceDelta.CONTENT | IResourceDelta.REPLACED)) != 0 ? FileChangeType.Changed : null;
			default:
				return null;
		}
	}

	private static void send(DidChangeWatchedFilesParams params) {
		// One server serves every project: the running one, whatever the project of the change. A null predicate, so that LSP4E neither
		// waits for the capabilities of the servers nor starts the stopped ones
		for (LanguageServerWrapper wrapper : LanguageServiceAccessor.getStartedWrappers(null, true)) {
			if (RestartServerHandler.SERVER_ID.equals(wrapper.serverDefinition.id)) {
				wrapper.sendNotification(server -> server.getWorkspaceService().didChangeWatchedFiles(params));
			}
		}
	}
}
