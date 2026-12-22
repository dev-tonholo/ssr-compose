package dev.tonholo.ssrcompose.producer.testing

import dev.tonholo.ssrcompose.producer.text.layoutlib.TextEngine
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextFont
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextIntrinsics
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextMeasurement
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextRequest

/** Loads any bytes, unless [refuses] them, and measures nothing. */
internal class FakeLoadingTextEngine(
    private val refuses: (ByteArray) -> Boolean = { false },
) : TextEngine {
    /** The files loaded so far. */
    val loadedFiles = mutableListOf<ByteArray>()

    override fun loadFont(bytes: ByteArray): TextFont {
        require(value = !refuses(bytes)) { "Refused font" }
        loadedFiles += bytes
        return object : TextFont {}
    }

    override fun measure(request: TextRequest): TextMeasurement = error(message = "Unexpected text measurement")

    override fun intrinsics(request: TextRequest): TextIntrinsics = error(message = "Unexpected text intrinsics")
}
