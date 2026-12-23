package org.openflexo.eclipse.fml;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

/**
 * The classpath and the JVM options of the FML language server: its distribution, described by fml-lsp.json, then the bundles of the
 * technology adapters, described by their bundle.json. The rules are those of the VS Code extension (lib/classpath.js).
 */
public final class ServerClasspath {

	private static final Pattern HEAP = Pattern.compile("(\\d+)([kKmMgG]?)");

	/** A jar with its Maven coordinates, group:name:version (null when unknown) */
	public record Jar(Path path, String coordinates) {

		String module() {
			String[] parts = parts();
			return parts.length >= 2 ? parts[0] + ":" + parts[1] : null;
		}

		String version() {
			String[] parts = parts();
			return parts.length >= 3 ? parts[2] : "";
		}

		private String[] parts() {
			return coordinates == null ? new String[0] : coordinates.split(":", 3);
		}
	}

	/** The server or the bundle of an adapter, as its manifest describes it */
	public record Distribution(String name, String version, String openflexoVersion, String heap, String mainClass, List<String> jvmOptions,
			List<Jar> jars, Path folder) {
	}

	private record Entry(Jar jar, String from) {
	}

	private final List<Jar> jars = new ArrayList<>();
	private final List<String> warnings = new ArrayList<>();
	private final List<String> jvmOptions;

	/**
	 * The jars of the server first. A module that the server has is left out of a bundle; a module present in several bundles is kept
	 * once, in its highest version.
	 */
	public ServerClasspath(Distribution server, Collection<Distribution> adapters) {
		Map<String, Entry> entries = new LinkedHashMap<>();
		for (Jar jar : server.jars()) {
			entries.put(key(jar), new Entry(jar, null));
		}
		for (Distribution adapter : adapters) {
			if (server.openflexoVersion() != null && adapter.openflexoVersion() != null
					&& !server.openflexoVersion().equals(adapter.openflexoVersion())) {
				warnings.add(adapter.name() + " was built for OpenFlexo " + adapter.openflexoVersion() + ", the server is "
						+ server.openflexoVersion() + " (loaded all the same)");
			}
			for (Jar jar : adapter.jars()) {
				Entry existing = entries.putIfAbsent(key(jar), new Entry(jar, adapter.name()));
				if (existing == null || existing.jar().version().equals(jar.version())) {
					continue;
				}
				if (existing.from() == null) {
					warnings.add(jar.module() + ": " + adapter.name() + " brings " + jar.version() + ", the server has "
							+ existing.jar().version() + " (kept)");
					continue;
				}
				boolean higher = compareVersions(jar.version(), existing.jar().version()) > 0;
				warnings.add(jar.module() + " is in " + existing.from() + " (" + existing.jar().version() + ") and " + adapter.name() + " ("
						+ jar.version() + "): " + (higher ? jar : existing.jar()).version() + " kept");
				if (higher) {
					entries.put(key(jar), new Entry(jar, adapter.name()));
				}
			}
		}
		entries.values().forEach(entry -> jars.add(entry.jar()));
		jvmOptions = jvmOptions(server, adapters);
	}

	public List<Jar> jars() {
		return jars;
	}

	/** What the user may want to know: versions that differ between the server and the bundles */
	public List<String> warnings() {
		return warnings;
	}

	/** The options of the manifest of the server, with the heap raised to the largest one a bundle advises */
	public List<String> jvmOptions() {
		return jvmOptions;
	}

	private static String key(Jar jar) {
		return jar.module() != null ? jar.module() : jar.path().toString();
	}

	private static List<String> jvmOptions(Distribution server, Collection<Distribution> adapters) {
		List<String> options = new ArrayList<>(server.jvmOptions());
		long advised = adapters.stream().mapToLong(adapter -> heapMegabytes(adapter.heap())).max().orElse(-1);
		long current = options.stream().filter(o -> o.startsWith("-Xmx")).mapToLong(o -> heapMegabytes(o.substring(4))).max().orElse(-1);
		if (advised > current) {
			options.removeIf(option -> option.startsWith("-Xmx"));
			options.add("-Xmx" + advised + "m");
		}
		return options;
	}

	/** @return the megabytes of a heap written as for -Xmx (512m, 2g), -1 when it cannot be read */
	static long heapMegabytes(String heap) {
		Matcher matcher = HEAP.matcher(heap == null ? "" : heap.trim());
		if (!matcher.matches()) {
			return -1;
		}
		long value = Long.parseLong(matcher.group(1));
		return switch (matcher.group(2).toLowerCase(Locale.ROOT)) {
			case "g" -> value * 1024;
			case "m" -> value;
			case "k" -> value / 1024;
			default -> value / (1024 * 1024);
		};
	}

	/**
	 * Numeric parts compared as numbers, others as text; a version with a qualifier (1.2-SNAPSHOT) is lower than the same one without.
	 * Final, GA and RELEASE name the bare version.
	 */
	public static int compareVersions(String a, String b) {
		List<String> left = versionParts(a);
		List<String> right = versionParts(b);
		for (int i = 0; i < Math.max(left.size(), right.size()); i++) {
			if (i >= left.size()) {
				return isNumber(right.get(i)) ? -1 : 1;
			}
			if (i >= right.size()) {
				return isNumber(left.get(i)) ? 1 : -1;
			}
			String x = left.get(i);
			String y = right.get(i);
			int result;
			if (isNumber(x) && isNumber(y)) {
				result = new java.math.BigInteger(x).compareTo(new java.math.BigInteger(y));
			} else if (isNumber(x) != isNumber(y)) {
				result = isNumber(x) ? 1 : -1;
			} else {
				result = x.compareTo(y);
			}
			if (result != 0) {
				return result;
			}
		}
		return 0;
	}

	private static List<String> versionParts(String version) {
		List<String> parts = new ArrayList<>(List.of(version.toLowerCase(Locale.ROOT).split("[.\\-+_]")));
		parts.removeAll(List.of("final", "ga", "release"));
		return parts;
	}

	private static boolean isNumber(String part) {
		return !part.isEmpty() && part.chars().allMatch(c -> c >= '0' && c <= '9');
	}

	/**
	 * Reads the manifest of a server (fml-lsp.json) or of a bundle (bundle.json) and checks that its jars are there
	 */
	public static Distribution read(Path folder, String manifestName) throws IOException {
		Path file = folder.resolve(manifestName);
		if (!Files.isRegularFile(file)) {
			throw new IOException(folder + " has no " + manifestName);
		}
		try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			JsonObject manifest = JsonParser.parseReader(reader).getAsJsonObject();
			List<String> options = new ArrayList<>();
			if (manifest.has("jvmOptions")) {
				manifest.getAsJsonArray("jvmOptions").forEach(option -> options.add(option.getAsString()));
			}
			List<Jar> jars = new ArrayList<>();
			for (JsonElement element : manifest.getAsJsonArray("jars")) {
				Path jar = folder.resolve(string(element.getAsJsonObject(), "file"));
				if (!Files.isRegularFile(jar)) {
					throw new IOException(jar + ", listed by " + manifestName + ", is missing");
				}
				jars.add(new Jar(jar, string(element.getAsJsonObject(), "coordinates")));
			}
			String name = string(manifest, "name");
			return new Distribution(name != null ? name : folder.getFileName().toString(), string(manifest, "version"),
					string(manifest, "openflexoVersion"), string(manifest, "heap"), string(manifest, "mainClass"), options, jars, folder);
		} catch (JsonParseException | IllegalStateException | NullPointerException e) {
			throw new IOException(file + " cannot be read: " + e.getMessage(), e);
		}
	}

	private static String string(JsonObject object, String key) {
		JsonElement value = object.get(key);
		return value == null || value.isJsonNull() ? null : value.getAsString();
	}
}
