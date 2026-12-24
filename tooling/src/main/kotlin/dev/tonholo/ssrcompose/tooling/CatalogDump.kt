package dev.tonholo.ssrcompose.tooling

import java.io.File

/** `ssrCatalogDump`: saves the built catalog bundle as the saved bundle of its version. */
public object CatalogDump {
    /**
     * Replaces `[savedRoot]/[version]` with the files of [bundleFolder], so any part file the new `manifest.json`
     * does not list is gone. The saved bundles of other versions are kept.
     *
     * @throws StepException when [version] is not a valid catalog version or [bundleFolder] holds no
     * `manifest.json`, in which case the saved bundle is kept as it was.
     */
    public fun run(bundleFolder: File, savedRoot: File, version: String) {
        savedCatalogBundles.dump(
            bundleFolder = bundleFolder,
            savedRoot = savedRoot,
            version = catalogVersionOf(text = version).value,
        )
    }
}
