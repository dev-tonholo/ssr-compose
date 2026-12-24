package dev.tonholo.ssrcompose.tooling

import dev.tonholo.ssrcompose.catalog.model.CatalogManifest
import dev.tonholo.ssrcompose.tooling.saved.SavedBundleSteps

internal val savedCatalogBundles = SavedBundleSteps(
    noun = "catalog",
    changedThing = "composable",
    manifestFile = CatalogManifest.FILE_NAME,
    bundleStep = CatalogStepNames.BUNDLE,
    dumpStep = CatalogStepNames.DUMP,
)
