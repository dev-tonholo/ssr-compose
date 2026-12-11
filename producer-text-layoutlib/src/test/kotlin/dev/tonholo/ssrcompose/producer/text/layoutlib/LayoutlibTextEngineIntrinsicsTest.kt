package dev.tonholo.ssrcompose.producer.text.layoutlib

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val SAMPLE_FONT_CASE = "roboto-regular/latin-short/24sp/x1.3"
private const val UNBOUNDED_WIDTH_PX = Int.MAX_VALUE

class LayoutlibTextEngineIntrinsicsTest {
    private val engine = testEngine()
    private val recording = DeviceRecording.tablet()
    private val fonts = engine.loadFonts(rows = recording.measurements)

    @Test
    fun `given every tablet row, when intrinsics are asked, then the max width is the box width laid out unbounded`() {
        // Arrange
        val requests = recording.measurements.map { it.request(font = fonts.getValue(key = it.fontFile)) }

        // Act
        val differences = requests.filter { request ->
            val unbounded = engine.measure(request = request.copy(widthPx = UNBOUNDED_WIDTH_PX))
            engine.intrinsics(request = request).maxWidthPx != unbounded.widthPx
        }

        // Assert
        assertEquals(expected = emptyList(), actual = differences.map { it.text })
    }

    @Test
    fun `given two words, when intrinsics are asked, then the min width is below the max and holds the first word`() {
        // Arrange
        val request = sampleRequest(text = "Sample home")
        val firstWordBox = engine.measure(request = sampleRequest(text = "Sample").copy(widthPx = UNBOUNDED_WIDTH_PX))

        // Act
        val intrinsics = engine.intrinsics(request = request)

        // Assert
        assertTrue(
            actual = intrinsics.minWidthPx < intrinsics.maxWidthPx,
            message = "min ${intrinsics.minWidthPx} max ${intrinsics.maxWidthPx}",
        )
        assertTrue(
            actual = intrinsics.minWidthPx >= firstWordBox.widthPx,
            message = "min ${intrinsics.minWidthPx} word ${firstWordBox.widthPx}",
        )
    }

    @Test
    fun `given every tablet row, when laid out at its min width, then no line ends inside a word`() {
        // Arrange
        val requests = recording.measurements.map { it.request(font = fonts.getValue(key = it.fontFile)) }

        // Act
        val splitWords = requests.filter { request ->
            val minWidthPx = engine.intrinsics(request = request).minWidthPx
            val measured = engine.measure(
                request = request.copy(widthPx = minWidthPx, maxLines = Int.MAX_VALUE, overflow = TextOverflow.Clip),
            )
            measured.lineEnds.any { end -> request.text.endsInsideWord(end = end) }
        }

        // Assert
        assertEquals(expected = emptyList(), actual = splitWords.map { it.text })
    }

    private fun sampleRequest(text: String): TextRequest {
        val row = recording.row(caseId = SAMPLE_FONT_CASE)
        return row.request(font = fonts.getValue(key = row.fontFile)).copy(text = text, maxLines = Int.MAX_VALUE)
    }

    private fun String.endsInsideWord(end: Int): Boolean =
        end in 1 until length && this[end - 1].isLetterOrDigit() && this[end].isLetterOrDigit()
}
