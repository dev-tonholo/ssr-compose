package dev.tonholo.ssrcompose.tooling.font

import dev.tonholo.ssrcompose.tooling.StepException
import java.io.File

/** `ssrFontDump`: saves the built font bundle as the saved bundle of its version. */
public object FontDump {
    /**
     * Replaces `[savedRoot]/[version]` with the files of [bundleFolder], so any file the new `fonts.json` does not
     * list is gone. The saved bundles of other versions are kept.
     *
     * @throws StepException when [version] is not a valid font version or [bundleFolder] holds no `fonts.json`,
     * in which case the saved bundle is kept as it was.
     */
    public fun run(bundleFolder: File, savedRoot: File, version: String) {
        savedFontBundles.dump(
            bundleFolder = bundleFolder,
            savedRoot = savedRoot,
            version = fontVersionOf(text = version).value,
        )
    }
}
