package dev.tonholo.ssrcompose.producer.testing

import dev.tonholo.ssrcompose.producer.text.layoutlib.TextEngine
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextFont
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextIntrinsics
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextMeasurement
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextRequest

internal object FakeTextEngine : TextEngine {
    override fun loadFont(bytes: ByteArray): TextFont = error(message = "Unexpected font load")

    override fun measure(request: TextRequest): TextMeasurement = error(message = "Unexpected text measurement")

    override fun intrinsics(request: TextRequest): TextIntrinsics = error(message = "Unexpected text intrinsics")
}
