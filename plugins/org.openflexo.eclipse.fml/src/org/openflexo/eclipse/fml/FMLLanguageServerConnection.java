package org.openflexo.eclipse.fml;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.URL;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import org.eclipse.core.resources.IResourceChangeEvent;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.FileLocator;
import org.eclipse.core.runtime.ILog;
import org.eclipse.core.runtime.Platform;
import org.eclipse.lsp4e.server.ProcessStreamConnectionProvider;
import org.eclipse.lsp4j.PublishDiagnosticsParams;
import org.eclipse.lsp4j.jsonrpc.messages.Message;
import org.eclipse.lsp4j.jsonrpc.messages.NotificationMessage;
import org.eclipse.lsp4j.services.LanguageServer;
import org.openflexo.eclipse.fml.ServerClasspath.Distribution;
import org.osgi.framework.Bundle;
import org.osgi.framework.FrameworkUtil;

/**
 * Starts the FML language server over its standard streams: the one embedded in this plug-in (server/, the distribution of fml-lsp) or
 * the local one of the preferences, with the Java of the preferences, by default the one that runs Eclipse. The technology
 * adapters are those of {@link TechnologyAdapters}.
 */
public class FMLLanguageServerConnection extends ProcessStreamConnectionProvider {

	/** Told the units the server has analysed, by their address, in the thread of the connection */
	private static final Set<Consumer<URI>> ANALYSIS_LISTENERS = new CopyOnWriteArraySet<>();

	private final FMLFileChanges fileChanges = new FMLFileChanges();

	static void addAnalysisListener(Consumer<URI> listener) {
		ANALYSIS_LISTENERS.add(listener);
	}

	static void removeAnalysisListener(Consumer<URI> listener) {
		ANALYSIS_LISTENERS.remove(listener);
	}

	/** The server publishes the diagnostics of a unit after each analysis, also when there is none */
	@Override
	public void handleMessage(Message message, LanguageServer server, URI root) {
		if (message instanceof NotificationMessage notification && notification.getParams() instanceof PublishDiagnosticsParams analysis) {
			URI uri = URI.create(analysis.getUri());
			ANALYSIS_LISTENERS.forEach(listener -> listener.accept(uri));
		}
	}

	@Override
	public void start() throws IOException {
		Bundle bundle = FrameworkUtil.getBundle(FMLLanguageServerConnection.class);
		Path server = serverFolder(bundle);
		// The main class, the options of the JVM and the jars are those of the manifests of the server and of the adapters
		Distribution distribution = ServerClasspath.read(server, "fml-lsp.json");
		Collection<Distribution> adapters = TechnologyAdapters.find();
		ServerClasspath classpath = new ServerClasspath(distribution, adapters);
		ILog log = Platform.getLog(FMLLanguageServerConnection.class);
		log.info("FML language server " + distribution.version() + ", technology adapters: " + (adapters.isEmpty() ? "FML and FML-RT only"
				: adapters.stream().map(a -> a.name() + " " + a.version() + " (" + a.folder() + ")").collect(Collectors.joining(", "))));
		classpath.warnings().forEach(log::warn);

		List<String> lines = new ArrayList<>();
		classpath.jvmOptions().forEach(option -> lines.add(quote(option)));
		for (String option : FMLPreferences.get(FMLPreferences.VM_ARGUMENTS).split("\\s+")) {
			if (!option.isEmpty()) {
				lines.add(quote(option));
			}
		}
		lines.add("-cp");
		lines.add(quote(classpath.jars().stream().map(jar -> jar.path().toString()).collect(Collectors.joining(File.pathSeparator))));
		lines.add(distribution.mainClass());

		// The classpath goes through a Java argument file: it can exceed the length of a Windows command line
		Path arguments = Platform.getStateLocation(bundle).toFile().toPath().resolve("fml-lsp.args");
		// In the encoding of the system, the one the Java launcher reads an argument file with (accented paths on Windows)
		Files.write(arguments, lines, Charset.forName(System.getProperty("native.encoding", "UTF-8")));

		List<String> command = new ArrayList<>();
		command.add(java());
		command.add("@" + arguments);
		setCommands(command);
		setWorkingDirectory(System.getProperty("user.home"));
		super.start();
		ResourcesPlugin.getWorkspace().addResourceChangeListener(fileChanges, IResourceChangeEvent.POST_CHANGE);
	}

	@Override
	public void stop() {
		ResourcesPlugin.getWorkspace().removeResourceChangeListener(fileChanges);
		super.stop();
	}

	private static String quote(String argument) {
		return "\"" + argument.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
	}

	private static Path serverFolder(Bundle bundle) throws IOException {
		String local = FMLPreferences.get(FMLPreferences.SERVER_FOLDER);
		Path folder;
		if (!local.isEmpty()) {
			folder = new File(local).toPath();
		} else {
			URL url = bundle.getEntry("server");
			if (url == null) {
				throw new IOException("This build of the FML plug-in does not embed the language server (scripts/Prepare.java)");
			}
			folder = new File(FileLocator.toFileURL(url).getPath()).toPath();
		}
		if (!Files.isDirectory(folder.resolve("lib")) || !Files.isRegularFile(folder.resolve("fml-lsp.json"))) {
			throw new IOException(folder + " is not a FML language server (no lib/ and fml-lsp.json): see Preferences > FML (OpenFlexo)");
		}
		return folder;
	}

	private static String java() throws IOException {
		String home = FMLPreferences.get(FMLPreferences.JAVA_HOME);
		if (home.isEmpty()) {
			home = System.getProperty("java.home");
		}
		File java = new File(new File(home, "bin"), Platform.OS_WIN32.equals(Platform.getOS()) ? "java.exe" : "java");
		if (!java.isFile()) {
			throw new IOException("No Java at " + java + ": see Preferences > FML (OpenFlexo)");
		}
		return java.getAbsolutePath();
	}
}
