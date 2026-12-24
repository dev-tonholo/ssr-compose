package dev.tonholo.ssrcompose.tooling.font

import dev.tonholo.ssrcompose.tooling.StepException
import java.io.File

/** `ssrFontCheck`: compares the built font bundle with the saved one of its version. */
public object FontCheck {
    /**
     * @param savedRoot the folder of the saved bundles, `ssr/fonts`, which holds one folder per version.
     * @throws StepException when no bundle is saved for [version], when [bundleFolder] holds no `fonts.json`, or when
     * any file differs, naming each one.
     */
    public fun run(bundleFolder: File, savedRoot: File, version: String) {
        savedFontBundles.check(
            bundleFolder = bundleFolder,
            savedRoot = savedRoot,
            version = fontVersionOf(text = version).value,
        )
    }
}
