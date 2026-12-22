package org.openflexo.eclipse.fml;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.net.URL;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.eclipse.core.resources.IResourceChangeEvent;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.FileLocator;
import org.eclipse.core.runtime.Platform;
import org.eclipse.lsp4e.server.ProcessStreamConnectionProvider;
import org.osgi.framework.Bundle;
import org.osgi.framework.FrameworkUtil;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * Starts the FML language server over its standard streams: the one embedded in this plug-in (server/, the distribution of fml-lsp) or
 * the local one of the preferences, with the Java of the preferences, by default the one that runs Eclipse.
 */
public class FMLLanguageServerConnection extends ProcessStreamConnectionProvider {

	private final FMLFileChanges fileChanges = new FMLFileChanges();

	@Override
	public void start() throws IOException {
		Bundle bundle = FrameworkUtil.getBundle(FMLLanguageServerConnection.class);
		Path server = serverFolder(bundle);
		List<String> jars;
		try (Stream<Path> files = Files.list(server.resolve("lib"))) {
			jars = files.map(Path::toString).filter(name -> name.endsWith(".jar")).sorted().collect(Collectors.toList());
		}

		// The main class and the options of the JVM are those of the manifest of the distribution
		JsonObject manifest;
		try (Reader reader = Files.newBufferedReader(server.resolve("fml-lsp.json"), StandardCharsets.UTF_8)) {
			manifest = JsonParser.parseReader(reader).getAsJsonObject();
		}
		List<String> lines = new ArrayList<>();
		for (JsonElement option : manifest.getAsJsonArray("jvmOptions")) {
			lines.add(quote(option.getAsString()));
		}
		for (String option : FMLPreferences.get(FMLPreferences.VM_ARGUMENTS).split("\\s+")) {
			if (!option.isEmpty()) {
				lines.add(quote(option));
			}
		}
		lines.add("-cp");
		lines.add(quote(String.join(File.pathSeparator, jars)));
		lines.add(manifest.get("mainClass").getAsString());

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
				throw new IOException("This build of the FML plug-in does not embed the language server (scripts/prepare.sh)");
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
