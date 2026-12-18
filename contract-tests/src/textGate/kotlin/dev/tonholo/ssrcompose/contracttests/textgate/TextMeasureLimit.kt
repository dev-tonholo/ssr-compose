package dev.tonholo.ssrcompose.contracttests.textgate

/**
 * How a case limits its text. A limit with no ellipsis clips. A null [maxHeightInDp] leaves the height unbounded.
 */
enum class TextMeasureLimit(
    val id: String,
    val maxLines: Int,
    val isEllipsis: Boolean,
    val maxHeightInDp: Int?,
) {
    None(id = "clip", maxLines = Int.MAX_VALUE, isEllipsis = false, maxHeightInDp = null),
    TwoLines(id = "two-lines-ellipsis", maxLines = TWO_LINES, isEllipsis = true, maxHeightInDp = null),
    TallBox(id = "ellipsis-in-40dp", maxLines = Int.MAX_VALUE, isEllipsis = true, maxHeightInDp = TALL_BOX_IN_DP),
    ShortBox(id = "ellipsis-in-20dp", maxLines = Int.MAX_VALUE, isEllipsis = true, maxHeightInDp = SHORT_BOX_IN_DP),
}

private const val TWO_LINES = 2
private const val TALL_BOX_IN_DP = 40
private const val SHORT_BOX_IN_DP = 20
