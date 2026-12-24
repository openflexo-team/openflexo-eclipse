import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Fills the plug-ins, before the build, with what they embed: the FML language server, its colouring grammar and its editing rules
 * (org.openflexo.eclipse.fml/server and /syntaxes), and the bundle of each technology adapter of adapters.properties
 * (org.openflexo.eclipse.fml.NAME/bundle).
 *
 * <pre>
 * java scripts/Prepare.java [--version 3.0-SNAPSHOT]          from Artifactory (maven.openflexo.org, anonymous read)
 * java scripts/Prepare.java --from-local WORKSPACE            from the local builds of the workspace that holds the repositories
 * </pre>
 *
 * Every jar is checked against the SHA-256 of its manifest. A program of one file, so that the build needs nothing but its Java.
 */
public class Prepare {

	private static final String REPOSITORY = "https://maven.openflexo.org/artifactory";
	private static final HttpClient HTTP = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
			.connectTimeout(Duration.ofSeconds(30)).build();

	public static void main(String[] args) throws Exception {
		String version = "3.0-SNAPSHOT";
		Path workspace = null;
		for (int i = 0; i < args.length; i += 2) {
			if (i + 1 < args.length && args[i].equals("--version")) {
				version = args[i + 1];
			}
			else if (i + 1 < args.length && args[i].equals("--from-local")) {
				workspace = Path.of(args[i + 1]).toAbsolutePath().normalize();
			}
			else {
				throw new IllegalArgumentException("Usage: Prepare.java [--version <version>] [--from-local <workspace>]");
			}
		}
		Path plugins = Path.of("plugins").toAbsolutePath();
		if (!Files.isDirectory(plugins.resolve("org.openflexo.eclipse.fml"))) {
			throw new IllegalStateException("Run it from the root of openflexo-eclipse");
		}
		Path work = Files.createTempDirectory("openflexo-eclipse");
		try {
			prepareServer(version, workspace, plugins.resolve("org.openflexo.eclipse.fml"), work);
			for (Map.Entry<String, String> adapter : adapters().entrySet()) {
				prepareAdapter(adapter.getValue(), version, workspace, plugins.resolve("org.openflexo.eclipse.fml." + adapter.getKey()), work);
			}
		} finally {
			delete(work);
		}
	}

	/** @return the adapters of adapters.properties, in its order: name of the plug-in, repository/module */
	private static Map<String, String> adapters() throws IOException {
		Map<String, String> adapters = new LinkedHashMap<>();
		for (String line : Files.readAllLines(Path.of("adapters.properties"))) {
			if (!line.isBlank() && !line.startsWith("#")) {
				String[] parts = line.split("=", 2);
				if (parts.length != 2 || !parts[1].contains("/")) {
					throw new IllegalStateException("adapters.properties: <name>=<repository>/<module> expected, found " + line);
				}
				adapters.put(parts[0].trim(), parts[1].trim());
			}
		}
		return adapters;
	}

	private static void prepareServer(String version, Path workspace, Path plugin, Path work) throws Exception {
		Path distribution;
		if (workspace != null) {
			distribution = workspace.resolve("openflexo-core/fml-lsp/build/install/fml-lsp");
			if (!Files.exists(distribution.resolve("fml-lsp.json"))) {
				throw new IllegalStateException(
						"No server at " + distribution + ": run ./gradlew :openflexo-core:fml-lsp:installDist from openflexo-dev");
			}
		}
		else {
			Path unzipped = work.resolve("fml-lsp");
			unzip(download("fml-lsp", version, "dist", work), unzipped);
			// The zip has one root folder, fml-lsp-<version>/
			distribution = single(unzipped, "");
		}
		if (!Files.isDirectory(distribution.resolve("editor"))) {
			throw new IllegalStateException("This fml-lsp has no editor/ (colouring grammar): it was built before CORE-F-46, rebuild openflexo-core");
		}
		Path server = plugin.resolve("server");
		delete(server);
		copy(distribution.resolve("lib"), server.resolve("lib"));
		Files.copy(distribution.resolve("fml-lsp.json"), server.resolve("fml-lsp.json"));
		Path syntaxes = plugin.resolve("syntaxes");
		delete(syntaxes);
		Files.createDirectories(syntaxes);
		for (String file : List.of("fml.tmLanguage.json", "language-configuration.json")) {
			Files.copy(distribution.resolve("editor").resolve(file), syntaxes.resolve(file));
		}
		System.out.println("fml-lsp: " + check(server, "fml-lsp.json") + " jars checked");
	}

	/** @param source the repository of the adapter and its module, repository/module */
	private static void prepareAdapter(String source, String version, Path workspace, Path plugin, Path work) throws Exception {
		String repository = source.substring(0, source.indexOf('/'));
		String module = source.substring(source.indexOf('/') + 1);
		Path zip;
		if (workspace != null) {
			Path distributions = workspace.resolve(source + "/build/distributions");
			if (!Files.isDirectory(distributions)) {
				throw new IllegalStateException("No bundle for " + module + ": run ./gradlew :" + repository + ":" + module + ":lspBundle from openflexo-dev");
			}
			zip = single(distributions, "-lsp-bundle.zip");
		}
		else {
			zip = download(module, version, "lsp-bundle", work);
		}
		Path bundle = plugin.resolve("bundle");
		delete(bundle);
		unzip(zip, bundle);
		System.out.println(module + ": " + check(bundle, "bundle.json") + " jars checked");
	}

	/** Downloads the zip of org.openflexo:module:version with a classifier, the latest snapshot for a -SNAPSHOT version */
	private static Path download(String module, String version, String classifier, Path work) throws Exception {
		boolean snapshot = version.endsWith("-SNAPSHOT");
		String folder = REPOSITORY + (snapshot ? "/openflexo-snapshot" : "/openflexo-release") + "/org/openflexo/" + module + "/" + version;
		String value = version;
		if (snapshot) {
			value = null;
			String metadata = get(folder + "/maven-metadata.xml", HttpResponse.BodyHandlers.ofString());
			Matcher blocks = Pattern.compile("<snapshotVersion>(.*?)</snapshotVersion>", Pattern.DOTALL).matcher(metadata);
			while (blocks.find()) {
				String block = blocks.group(1);
				if (block.contains("<classifier>" + classifier + "</classifier>") && block.contains("<extension>zip</extension>")) {
					value = block.replaceAll("(?s).*<value>(.*?)</value>.*", "$1");
				}
			}
			if (value == null) {
				throw new IOException("No " + classifier + " zip for " + module + ":" + version + " on " + REPOSITORY);
			}
		}
		String url = folder + "/" + module + "-" + value + "-" + classifier + ".zip";
		System.out.println("Downloading " + url);
		return get(url, HttpResponse.BodyHandlers.ofFile(work.resolve(module + ".zip")));
	}

	private static <T> T get(String url, HttpResponse.BodyHandler<T> handler) throws Exception {
		HttpResponse<T> response = HTTP.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofMinutes(5)).build(), handler);
		if (response.statusCode() != 200) {
			throw new IOException(url + ": HTTP " + response.statusCode());
		}
		return response.body();
	}

	/** Every jar of the manifest is there with its SHA-256, and lib/ holds no other file */
	private static int check(Path folder, String manifest) throws Exception {
		Matcher jars = Pattern.compile("\"file\"\\s*:\\s*\"([^\"]+)\"[^}]*?\"sha256\"\\s*:\\s*\"([0-9a-f]{64})\"")
				.matcher(Files.readString(folder.resolve(manifest)));
		Set<Path> listed = new HashSet<>();
		while (jars.find()) {
			Path jar = folder.resolve(jars.group(1)).normalize();
			byte[] digest = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(jar));
			if (!HexFormat.of().formatHex(digest).equals(jars.group(2))) {
				throw new IOException(jar + " does not have the SHA-256 of " + manifest);
			}
			listed.add(jar);
		}
		try (Stream<Path> files = Files.list(folder.resolve("lib"))) {
			Set<Path> present = new HashSet<>(files.toList());
			if (listed.isEmpty() || !present.equals(listed)) {
				throw new IOException(folder.resolve("lib") + " does not hold exactly the jars of " + manifest);
			}
		}
		return listed.size();
	}

	private static Path single(Path folder, String suffix) throws IOException {
		try (Stream<Path> files = Files.list(folder)) {
			List<Path> found = files.filter(f -> f.getFileName().toString().endsWith(suffix)).toList();
			if (found.size() != 1) {
				throw new IOException("One *" + suffix + " expected in " + folder + ", found " + found);
			}
			return found.get(0);
		}
	}

	private static void unzip(Path zip, Path folder) throws IOException {
		try (InputStream in = Files.newInputStream(zip); ZipInputStream entries = new ZipInputStream(in)) {
			for (ZipEntry entry = entries.getNextEntry(); entry != null; entry = entries.getNextEntry()) {
				Path target = folder.resolve(entry.getName()).normalize();
				if (!target.startsWith(folder)) {
					throw new IOException(zip + " holds " + entry.getName());
				}
				if (entry.isDirectory()) {
					Files.createDirectories(target);
				}
				else {
					Files.createDirectories(target.getParent());
					Files.copy(entries, target, StandardCopyOption.REPLACE_EXISTING);
				}
			}
		}
	}

	private static void copy(Path from, Path to) throws IOException {
		Files.createDirectories(to);
		try (Stream<Path> files = Files.list(from)) {
			for (Path file : files.toList()) {
				Files.copy(file, to.resolve(file.getFileName()));
			}
		}
	}

	private static void delete(Path path) throws IOException {
		if (!Files.exists(path)) {
			return;
		}
		try (Stream<Path> files = Files.walk(path)) {
			files.sorted((a, b) -> b.compareTo(a)).forEach(f -> {
				try {
					Files.delete(f);
				} catch (IOException e) {
					throw new UncheckedIOException(e);
				}
			});
		}
	}
}
