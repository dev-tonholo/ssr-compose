package app.fixture

import dev.tonholo.ssrcompose.producer.text.layoutlib.TextEngine
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextFont
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextIntrinsics
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextMeasurement
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextRequest

private const val FIXED_TEXT_SIZE_PX = 10

internal object FixtureTextEngine : TextEngine {
    override fun loadFont(bytes: ByteArray): TextFont = object : TextFont {}

    override fun measure(request: TextRequest): TextMeasurement = TextMeasurement(
        heightPx = FIXED_TEXT_SIZE_PX,
        widthPx = FIXED_TEXT_SIZE_PX,
        lineEnds = listOf(request.text.length),
        lineRightsPx = listOf(FIXED_TEXT_SIZE_PX.toFloat()),
        lineBottomsPx = listOf(FIXED_TEXT_SIZE_PX),
        isLastLineEllipsized = false,
        firstBaselinePx = FIXED_TEXT_SIZE_PX,
        lastBaselinePx = FIXED_TEXT_SIZE_PX,
    )

    override fun intrinsics(request: TextRequest): TextIntrinsics =
        TextIntrinsics(minWidthPx = FIXED_TEXT_SIZE_PX, maxWidthPx = FIXED_TEXT_SIZE_PX)
}
