package dev.tonholo.ssrcompose.contracttests.textgate

/**
 * The cases of the check that measuring a text again in a fixed box of its measured size gives the same lines.
 */
object TextMeasureCases {
    private const val LINE_HEIGHT_PER_FONT_SIZE = 1.5f

    private val sizesInSp = listOf(12f, 16f, 24f)
    private val fontScales = listOf(1f, 1.04f, 1.3f)
    private val lineHeightFactors = listOf(null, LINE_HEIGHT_PER_FONT_SIZE)

    val all: List<TextMeasureCase> = TextGateFont.entries.flatMap { font ->
        TextGateSample.entries.flatMap { sample -> variantsOf(font = font, sample = sample) }
    }

    private fun variantsOf(font: TextGateFont, sample: TextGateSample): List<TextMeasureCase> =
        sizesInSp.flatMap { size ->
            fontScales.flatMap { scale ->
                lineHeightFactors.flatMap { factor ->
                    TextMeasureLimit.entries.map { limit ->
                        TextMeasureCase(
                            font = font,
                            sample = sample,
                            sizeInSp = size,
                            fontScale = scale,
                            lineHeightInSp = factor?.let { size * it },
                            limit = limit,
                        )
                    }
                }
            }
        }
}
