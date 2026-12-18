package dev.tonholo.ssrcompose.contracttests.textgate

import kotlin.math.roundToInt

/**
 * The width constraints every case is laid out with.
 */
enum class TextMeasureConstraint {
    Unbounded,
    UpTo200Dp,
    Fixed200Dp,
    MinAboveOwnWidth,
    ;

    /**
     * [ownWidthInPx] is the width the text takes with no width bound, read by [MinAboveOwnWidth] only.
     */
    fun queryFor(density: Float, ownWidthInPx: Int, maxHeightInDp: Int?): TextQuery {
        val boundedWidth = pixelsOf(sizeInDp = BOUNDED_WIDTH_IN_DP, density = density)
        val maxHeight = maxHeightInDp?.let { pixelsOf(sizeInDp = it, density = density) }
        val minWidth = when (this) {
            Unbounded, UpTo200Dp -> 0
            Fixed200Dp -> boundedWidth
            MinAboveOwnWidth -> ownWidthInPx + pixelsOf(sizeInDp = ABOVE_OWN_WIDTH_IN_DP, density = density)
        }
        val maxWidth = when (this) {
            Unbounded, MinAboveOwnWidth -> null
            UpTo200Dp, Fixed200Dp -> boundedWidth
        }
        return TextQuery(minWidthInPx = minWidth, maxWidthInPx = maxWidth, maxHeightInPx = maxHeight)
    }

    private fun pixelsOf(sizeInDp: Int, density: Float): Int = (sizeInDp * density).roundToInt()
}

private const val BOUNDED_WIDTH_IN_DP = 200
private const val ABOVE_OWN_WIDTH_IN_DP = 40
