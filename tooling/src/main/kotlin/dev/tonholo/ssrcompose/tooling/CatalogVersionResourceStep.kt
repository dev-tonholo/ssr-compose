package dev.tonholo.ssrcompose.tooling

import dev.tonholo.ssrcompose.core.catalog.CatalogVersionResource
import dev.tonholo.ssrcompose.tooling.output.OutputFolder
import dev.tonholo.ssrcompose.tooling.output.RelativePath
import java.io.File

/** `ssrCatalogVersion<Variant>`: writes the resource that carries the app's catalog version to the consumer. */
public object CatalogVersionResourceStep {
    private val RESOURCE_PATH = RelativePath(value = CatalogVersionResource.PATH)

    /**
     * Empties [resourceFolder] and writes the catalog version resource into it.
     *
     * @throws StepException when [version] is not a valid catalog version.
     */
    public fun run(version: String, resourceFolder: File) {
        val catalogVersion = catalogVersionOf(text = version)
        OutputFolder(root = resourceFolder).apply {
            clear()
            write(path = RESOURCE_PATH, bytes = CatalogVersionResource.write(version = catalogVersion))
        }
    }
}
