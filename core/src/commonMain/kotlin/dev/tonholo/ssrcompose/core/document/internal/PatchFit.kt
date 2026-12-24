package dev.tonholo.ssrcompose.core.document.internal

import dev.tonholo.ssrcompose.core.document.PatchDoesNotFitException

internal inline fun fitsOnlyIf(condition: Boolean, reason: () -> String) {
    if (!condition) throw PatchDoesNotFitException(message = reason())
}

/** Runs [build], which makes or checks what a patch changes, and turns a broken document rule into a misfit. */
internal inline fun <T> keepingRules(build: () -> T): T = try {
    build()
} catch (cause: IllegalArgumentException) {
    throw misfitFrom(cause = cause)
}

internal fun misfitFrom(cause: IllegalArgumentException): PatchDoesNotFitException =
    PatchDoesNotFitException(message = cause.message.orEmpty())
