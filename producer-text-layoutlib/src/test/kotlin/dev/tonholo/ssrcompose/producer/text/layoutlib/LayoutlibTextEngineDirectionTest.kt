package dev.tonholo.ssrcompose.producer.text.layoutlib

import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

private const val ROBOTO_CASE = "roboto-regular/latin-short/24sp/x1.3"
private const val TEXT_SIZE_PX = 36f
private const val WRAP_WIDTH_PX = 160
private const val ARABIC_FIRST = "سلام Hello world"
private const val LATIN_FIRST = "Hello سلام world"
private const val PLAIN_LATIN = "Hello"
private const val LINE_HEIGHT_SP = 36f
private const val LINE_HEIGHT_PX = 36f
private const val FONT_SCALE = 1f
private const val FIRST_LINE_END = 10
private const val LTR_FIRST_LINE_RIGHT_PX = 157f
private const val LTR_LAST_LINE_RIGHT_PX = 89f

class LayoutlibTextEngineDirectionTest {
    private val engine = testEngine()
    private val font =
        engine.loadFont(bytes = classpathBytes(path = DeviceRecording.tablet().row(caseId = ROBOTO_CASE).fontFile))

    @Test
    fun `given LTR layout with Arabic first, when measured, then both lines align left`() {
        // Arrange
        val request = TextRequest(
            text = ARABIC_FIRST,
            font = font,
            sizePx = TEXT_SIZE_PX,
            widthPx = WRAP_WIDTH_PX,
            locale = Locale.US,
            layoutDirection = TextLayoutDirection.Ltr,
        )

        // Act
        val measured = engine.measure(request = request)

        // Assert
        assertEquals(expected = listOf(FIRST_LINE_END, ARABIC_FIRST.length), actual = measured.lineEnds)
        assertEquals(expected = listOf(LTR_FIRST_LINE_RIGHT_PX, LTR_LAST_LINE_RIGHT_PX), actual = measured.lineRightsPx)
    }

    @Test
    fun `given RTL layout with Latin first, when measured, then both lines align right`() {
        // Arrange
        val request = TextRequest(
            text = LATIN_FIRST,
            font = font,
            sizePx = TEXT_SIZE_PX,
            widthPx = WRAP_WIDTH_PX,
            locale = Locale.US,
            layoutDirection = TextLayoutDirection.Rtl,
        )

        // Act
        val measured = engine.measure(request = request)

        // Assert
        val rightEdgePx = WRAP_WIDTH_PX.toFloat()
        assertEquals(expected = listOf(FIRST_LINE_END, LATIN_FIRST.length), actual = measured.lineEnds)
        assertEquals(expected = listOf(rightEdgePx, rightEdgePx), actual = measured.lineRightsPx)
    }

    @Test
    fun `given RTL layout with plain Latin text, when measured, then its line right equals the box width`() {
        // Arrange
        val request = TextRequest(
            text = PLAIN_LATIN,
            font = font,
            sizePx = TEXT_SIZE_PX,
            widthPx = WRAP_WIDTH_PX,
            locale = Locale.US,
            lineHeight = TextLineHeight(
                sp = LINE_HEIGHT_SP,
                px = LINE_HEIGHT_PX,
                sizePxAsSp = TEXT_SIZE_PX,
                fontScale = FONT_SCALE,
            ),
            layoutDirection = TextLayoutDirection.Rtl,
        )

        // Act
        val measured = engine.measure(request = request)

        // Assert
        assertEquals(expected = listOf(measured.widthPx.toFloat()), actual = measured.lineRightsPx)
    }
}
