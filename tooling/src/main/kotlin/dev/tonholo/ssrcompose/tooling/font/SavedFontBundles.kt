package dev.tonholo.ssrcompose.tooling.font

import dev.tonholo.ssrcompose.core.font.FontBundleManifest
import dev.tonholo.ssrcompose.tooling.saved.SavedBundleKind

internal val savedFontBundles = SavedBundleKind(
    noun = "font",
    changedThing = "font",
    manifestFile = FontBundleManifest.FILE_NAME,
    bundleStep = FontStepNames.BUNDLE,
    dumpStep = FontStepNames.DUMP,
)
