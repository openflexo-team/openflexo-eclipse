package org.openflexo.eclipse.fml;

import org.eclipse.core.runtime.Platform;
import org.eclipse.core.runtime.preferences.InstanceScope;
import org.eclipse.jface.preference.IPreferenceStore;
import org.eclipse.ui.preferences.ScopedPreferenceStore;

/** The settings of the FML language server */
public final class FMLPreferences {

	static final String PLUGIN_ID = "org.openflexo.eclipse.fml";

	/** Folder of the Java that runs the server; empty: the Java that runs Eclipse */
	static final String JAVA_HOME = "javaHome";
	/** Options of the JVM of the server, added after those of its manifest, separated by spaces */
	static final String VM_ARGUMENTS = "vmArguments";
	/** Folder of a server built locally (lib/ and fml-lsp.json); empty: the embedded one */
	static final String SERVER_FOLDER = "serverFolder";
	/** Folders of bundles of technology adapters built locally (bundle.json and lib/), separated as a path */
	static final String ADAPTER_FOLDERS = "adapterFolders";

	/** Whether the Outline view selects the object of the caret (a button of the view) */
	static final String LINK_OUTLINE = "linkOutline";

	private static ScopedPreferenceStore store;

	static synchronized IPreferenceStore store() {
		if (store == null) {
			store = new ScopedPreferenceStore(InstanceScope.INSTANCE, PLUGIN_ID);
		}
		return store;
	}

	static String get(String key) {
		return Platform.getPreferencesService().getString(PLUGIN_ID, key, "", null).trim();
	}

	private FMLPreferences() {
	}
}
