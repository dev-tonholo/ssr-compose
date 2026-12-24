package dev.tonholo.ssrcompose.consumer.internal

import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.catalog.CatalogVersionResource

/** Reads the catalog version that the build wrote into the app. */
internal object CatalogVersionLoader {
    /**
     * Returns the catalog version found through [classLoader], or null when the app holds none.
     *
     * @throws IllegalArgumentException when the resource does not hold a catalog version.
     */
    fun load(classLoader: ClassLoader): CatalogVersion? =
        classLoader.getResourceAsStream(CatalogVersionResource.PATH)?.use { stream ->
            CatalogVersionResource.read(bytes = stream.readBytes())
        }
}
