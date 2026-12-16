package dev.tonholo.ssrcompose.producer.text.layoutlib

import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi

/**
 * The laid out text, in px from its top. [widthPx] is the width of its box. [lineEnds] holds, for each line, the
 * index in the text where Compose ends its visible characters, or where an ellipsis cuts it. [lineRightsPx] holds
 * each line's right edge and [lineBottomsPx] its bottom.
 */
@InternalSsrComposeApi
public data class TextMeasurement(
    public val heightPx: Int,
    public val widthPx: Int,
    public val lineEnds: List<Int>,
    public val lineRightsPx: List<Float>,
    public val lineBottomsPx: List<Int>,
    public val isLastLineEllipsized: Boolean,
    public val firstBaselinePx: Int,
    public val lastBaselinePx: Int,
) {
    public val lineCount: Int
        get() = lineEnds.size
}
