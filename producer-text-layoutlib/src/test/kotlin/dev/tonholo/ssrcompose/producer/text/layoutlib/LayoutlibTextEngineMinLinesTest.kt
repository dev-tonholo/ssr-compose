package dev.tonholo.ssrcompose.producer.text.layoutlib

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

private const val SAMPLE_FONT_CASE = "roboto-regular/latin-short/24sp/x1.3"
private const val TEXT_OF_SEVERAL_LINES = "A text long enough to wrap onto several lines at the width of this tablet row"
private const val DIFFERENCES_SHOWN = 3

class LayoutlibTextEngineMinLinesTest {
    private val engine = testEngine()

    @Test
    fun `given every row of every recording, when asked for the row's line count, then the height is the recorded one`() {
        // Arrange
        val recordings = DeviceRecording.namesInTheFolder().associateWith(valueSelector = DeviceRecording::named)

        // Act
        val differences = recordings.flatMap { (name, recording) ->
            val fonts = engine.loadFonts(rows = recording.measurements)
            recording.measurements.mapNotNull { row ->
                val request = row.request(font = fonts.getValue(key = row.fontFile))
                val heightPx = engine.minLinesHeightPx(request = request, minLines = row.lineCount)
                "$name ${row.caseId}: device ${row.heightInPx}, rule $heightPx".takeIf { heightPx != row.heightInPx }
            }
        }

        // Assert
        assertEquals(expected = emptyList(), actual = differences.take(n = DIFFERENCES_SHOWN))
    }

    @Test
    fun `given a text of several lines in a one-line row's style, when asked for minLines 1, then the height is the row's one line`() {
        // Arrange
        val recording = DeviceRecording.tablet()
        val row = recording.row(caseId = SAMPLE_FONT_CASE)
        check(value = row.lineCount == 1) { "$SAMPLE_FONT_CASE must be a one-line row" }
        val request = row.request(font = engine.loadFonts(rows = recording.measurements).getValue(key = row.fontFile))
            .copy(text = TEXT_OF_SEVERAL_LINES)

        // Act
        val heightPx = engine.minLinesHeightPx(request = request, minLines = 1)

        // Assert
        assertEquals(expected = row.heightInPx, actual = heightPx)
    }

    @Test
    fun `given minLines Int MAX_VALUE, when asked, then the height is Int MAX_VALUE`() {
        // Arrange
        val request = sampleRequest()

        // Act
        val heightPx = engine.minLinesHeightPx(request = request, minLines = Int.MAX_VALUE)

        // Assert
        assertEquals(expected = Int.MAX_VALUE, actual = heightPx)
    }

    @Test
    fun `given minLines 0, when asked, then it is refused`() {
        // Arrange
        val request = sampleRequest()

        // Act and assert
        assertFailsWith<IllegalArgumentException> { engine.minLinesHeightPx(request = request, minLines = 0) }
    }

    private fun sampleRequest(): TextRequest {
        val recording = DeviceRecording.tablet()
        val row = recording.row(caseId = SAMPLE_FONT_CASE)
        return row.request(font = engine.loadFonts(rows = recording.measurements).getValue(key = row.fontFile))
    }
}
