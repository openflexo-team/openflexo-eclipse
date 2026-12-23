package org.openflexo.eclipse.fml;

import java.util.List;
import java.util.concurrent.CompletableFuture;

import org.eclipse.lsp4j.TextDocumentIdentifier;
import org.eclipse.lsp4j.jsonrpc.services.JsonRequest;
import org.eclipse.lsp4j.services.LanguageServer;

/** The FML language server as LSP4E sees it (attribute serverInterface of plugin.xml): with the requests proper to OpenFlexo */
public interface FMLServer extends LanguageServer {

	/** The objects of a unit with their OpenFlexo nature; null when there is no outline to give now (the text does not parse) */
	@JsonRequest("fml/outline")
	CompletableFuture<List<OutlineNode>> outline(TextDocumentIdentifier document);
}
