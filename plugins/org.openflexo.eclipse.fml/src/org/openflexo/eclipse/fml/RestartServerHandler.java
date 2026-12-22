package org.openflexo.eclipse.fml;

import org.eclipse.core.commands.AbstractHandler;
import org.eclipse.core.commands.ExecutionEvent;
import org.eclipse.lsp4e.LanguageServerWrapper;
import org.eclipse.lsp4e.LanguageServiceAccessor;

/** Restarts the running FML language server; a server not started yet starts with the next FML editor */
public class RestartServerHandler extends AbstractHandler {

	static final String SERVER_ID = "org.openflexo.eclipse.fml.server";

	@Override
	public Object execute(ExecutionEvent event) {
		restartServer();
		return null;
	}

	static void restartServer() {
		for (LanguageServerWrapper wrapper : LanguageServiceAccessor.getStartedWrappers(null, false)) {
			if (SERVER_ID.equals(wrapper.serverDefinition.id)) {
				wrapper.restart();
			}
		}
	}
}
