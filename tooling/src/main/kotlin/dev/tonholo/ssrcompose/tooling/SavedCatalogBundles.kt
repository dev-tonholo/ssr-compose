package dev.tonholo.ssrcompose.tooling

import dev.tonholo.ssrcompose.catalog.model.CatalogManifest
import dev.tonholo.ssrcompose.tooling.saved.SavedBundleKind

internal val savedCatalogBundles = SavedBundleKind(
    noun = "catalog",
    changedThing = "composable",
    manifestFile = CatalogManifest.FILE_NAME,
    bundleStep = CatalogStepNames.BUNDLE,
    dumpStep = CatalogStepNames.DUMP,
)
