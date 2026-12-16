package dev.tonholo.ssrcompose.consumer.internal.document

/** Records the [density] at which a document was checked and whether Compose can measure it. */
internal data class MeasurableCheck(
    val density: Float,
    val isMeasurable: Boolean,
)
