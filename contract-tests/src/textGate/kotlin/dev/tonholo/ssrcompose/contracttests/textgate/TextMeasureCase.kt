package dev.tonholo.ssrcompose.contracttests.textgate

/**
 * One text measured twice: under a query's constraints, then again in a fixed box of the size it measured. A null
 * [lineHeightInSp] sets no line height.
 */
data class TextMeasureCase(
    val font: TextGateFont,
    val sample: TextGateSample,
    val sizeInSp: Float,
    val fontScale: Float,
    val lineHeightInSp: Float?,
    val limit: TextMeasureLimit,
) {
    val id: String
        get() = "${font.id}/${sample.id}/${sizeInSp}sp/scale-$fontScale/line-height-$lineHeightInSp/${limit.id}"
}
