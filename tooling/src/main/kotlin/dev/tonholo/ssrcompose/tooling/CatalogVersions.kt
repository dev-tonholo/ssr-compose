package dev.tonholo.ssrcompose.tooling

import dev.tonholo.ssrcompose.core.catalog.CatalogVersion

internal fun catalogVersionOf(text: String): CatalogVersion = try {
    CatalogVersion(value = text)
} catch (cause: IllegalArgumentException) {
    throw StepException(message = "The catalog version \"$text\" is not valid: ${cause.message}", cause = cause)
}
