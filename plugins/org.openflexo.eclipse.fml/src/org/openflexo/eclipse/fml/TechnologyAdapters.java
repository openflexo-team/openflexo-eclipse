package org.openflexo.eclipse.fml;

import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.eclipse.core.runtime.FileLocator;
import org.eclipse.core.runtime.IConfigurationElement;
import org.eclipse.core.runtime.ILog;
import org.eclipse.core.runtime.Platform;
import org.openflexo.eclipse.fml.ServerClasspath.Distribution;
import org.osgi.framework.Bundle;

/**
 * The technology adapters given to the FML language server: the bundles built locally, whose folders are in the preferences, then those
 * of the installed plug-ins (extension point technologyAdapters). A local bundle replaces the one of a plug-in for the same adapter.
 */
public final class TechnologyAdapters {

	private static final String EXTENSION_POINT = FMLPreferences.PLUGIN_ID + ".technologyAdapters";

	private static final ILog LOG = Platform.getLog(TechnologyAdapters.class);

	/** @return the bundles by adapter; one that cannot be read is left out, with a warning in the log */
	public static Collection<Distribution> find() {
		Map<String, Distribution> adapters = new LinkedHashMap<>();
		for (String folder : localFolders()) {
			try {
				add(adapters, Path.of(folder));
			} catch (IOException | InvalidPathException e) {
				LOG.warn("The technology adapter of the folder " + folder + " is ignored: " + e.getMessage());
			}
		}
		for (IConfigurationElement element : Platform.getExtensionRegistry().getConfigurationElementsFor(EXTENSION_POINT)) {
			String plugin = element.getContributor().getName();
			try {
				Bundle bundle = Platform.getBundle(plugin);
				URL url = bundle == null ? null : bundle.getEntry(element.getAttribute("bundle"));
				if (url == null) {
					throw new IOException("it has no folder " + element.getAttribute("bundle"));
				}
				add(adapters, new File(FileLocator.toFileURL(url).getPath()).toPath());
			} catch (IOException e) {
				LOG.warn("The technology adapter of the plug-in " + plugin + " is ignored: " + e.getMessage());
			}
		}
		return adapters.values();
	}

	/** @return true when the adapter comes from a folder of the preferences, not from a plug-in */
	static boolean isLocal(Distribution adapter) {
		return localFolders().contains(adapter.folder().toString());
	}

	private static List<String> localFolders() {
		return Arrays.stream(FMLPreferences.get(FMLPreferences.ADAPTER_FOLDERS).split(File.pathSeparator)).map(String::trim)
				.filter(folder -> !folder.isEmpty()).collect(Collectors.toList());
	}

	private static void add(Map<String, Distribution> adapters, Path folder) throws IOException {
		Distribution adapter = ServerClasspath.read(folder, "bundle.json");
		adapters.putIfAbsent(adapter.name(), adapter);
	}

	private TechnologyAdapters() {
	}
}
