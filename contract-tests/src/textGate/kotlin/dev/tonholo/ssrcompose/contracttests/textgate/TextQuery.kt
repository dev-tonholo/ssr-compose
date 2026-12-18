package dev.tonholo.ssrcompose.contracttests.textgate

/**
 * The constraints one text is laid out with, in whole pixels. A null maximum is unbounded.
 */
data class TextQuery(
    val minWidthInPx: Int,
    val maxWidthInPx: Int?,
    val maxHeightInPx: Int?,
)
