package dev.tonholo.ssrcompose.gradle

import dev.tonholo.ssrcompose.catalog.bundle.SizeCap
import org.gradle.api.GradleException

/** `catalogFileSizeLimit` as the cap the catalog steps take. */
internal object CatalogSizeCaps {
    private val SUPPORTED = 0L..Int.MAX_VALUE.toLong()

    fun of(limit: Long): SizeCap {
        if (limit !in SUPPORTED) {
            throw GradleException(
                "catalogFileSizeLimit must be from ${SUPPORTED.first} to ${SUPPORTED.last} bytes, was $limit",
            )
        }
        return SizeCap(bytes = limit.toInt())
    }
}
