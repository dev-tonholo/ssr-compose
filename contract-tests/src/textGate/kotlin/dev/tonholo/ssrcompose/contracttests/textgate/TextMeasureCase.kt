package dev.tonholo.ssrcompose.contracttests.textgate

/**
 * One text laid out both by drawing it and by measuring it. A null [lineHeightInSp] sets no line height.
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
