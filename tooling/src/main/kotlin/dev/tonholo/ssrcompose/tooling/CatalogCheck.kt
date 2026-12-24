package dev.tonholo.ssrcompose.tooling

import java.io.File

/** `ssrCatalogCheck`: compares the built catalog bundle with the saved one of its version. */
public object CatalogCheck {
    /**
     * @param savedRoot the folder of the saved bundles, `ssr/catalogs`, which holds one folder per version.
     * @throws StepException when [version] is not a valid catalog version, when no bundle is saved for it, when
     * [bundleFolder] holds no `manifest.json`, or when any file differs, naming each one.
     */
    public fun run(bundleFolder: File, savedRoot: File, version: String) {
        savedCatalogBundles.check(
            bundleFolder = bundleFolder,
            savedRoot = savedRoot,
            version = catalogVersionOf(text = version).value,
        )
    }
}
