package dev.tonholo.ssrcompose.consumer.internal.read

/**
 * Hears about a placed component that a binding could not read, while a session shows it.
 */
internal fun interface PlacedProblemReporter {
    fun report(call: ComponentCall)
}
