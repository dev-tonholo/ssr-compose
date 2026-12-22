package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.platform.ResourceFont
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import dev.tonholo.ssrcompose.consumer.testing.TEXT_SIZE_SP
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.hasInkAt
import dev.tonholo.ssrcompose.consumer.testing.inkBounds
import dev.tonholo.ssrcompose.consumer.testing.pixels
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.consumer.testing.textBox
import dev.tonholo.ssrcompose.consumer.testing.textLayoutOf
import dev.tonholo.ssrcompose.consumer.testing.withDesktopScene
import dev.tonholo.ssrcompose.consumer.testing.withDrawnDocument
import dev.tonholo.ssrcompose.core.document.TextStyleSpec
import kotlin.math.ceil
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val STEM = "I"
private const val SAMPLE = "Served by the producer"
private const val LARGE_SIZE_SP = 100f
private const val HALF_OPAQUE = 0.5f
private const val BOLD_WEIGHT = 700
private const val REGULAR_ROBOTO_RESOURCE = "fonts/ttf/Roboto/Roboto-Regular.ttf"

/** An italic stem of 71 px leans about 15 px, and an upright one not at all. */
private const val LEAST_ITALIC_LEAN_PX = 8

/** The bold stem of Roboto is about half as wide again as the regular one. */
private const val LEAST_BOLD_RATIO = 1.3f

private fun <T> drawnStem(style: TextStyleSpec, read: (PixelMap) -> T): T {
    val text = textBox(text = STEM, style = style.copy(size = LARGE_SIZE_SP))
    return withDrawnDocument(document = documentOf(text)) { scene -> read(scene.pixels()) }
}

private fun PixelMap.firstInkColumn(row: Int): Int = (0 until width).first { x -> hasInkAt(x = x, y = row) }

/** How far right the top of the drawn stem starts from where its bottom starts. */
private fun PixelMap.lean(): Int {
    val bounds = inkBounds()
    return firstInkColumn(row = bounds.top + 1) - firstInkColumn(row = bounds.bottom - 2)
}

private fun PixelMap.inkedPixelsInMiddleRow(): Int {
    val row = inkBounds().center.y
    return (0 until width).count { x -> this[x, row].alpha > HALF_OPAQUE }
}

private fun widthInRegularRoboto(text: String): Int {
    var width = 0
    withDesktopScene { scene ->
        scene.setContent {
            val measurer = rememberTextMeasurer()
            SideEffect {
                val roboto = FontFamily(ResourceFont(name = REGULAR_ROBOTO_RESOURCE))
                val style = TextStyle(fontFamily = roboto, fontSize = TEXT_SIZE_SP.sp)
                width = measurer.measure(text = text, style = style).size.width
            }
        }
        scene.render().close()
    }
    return width
}

class DrawnTextFaceTest {
    @Test
    fun `given an italic text, when drawn, then its stem leans to the right`() {
        // Arrange
        val italic = plainStyle().copy(italic = true)

        // Act
        val lean = drawnStem(style = italic) { pixels -> pixels.lean() }

        // Assert
        assertTrue(actual = lean >= LEAST_ITALIC_LEAN_PX, message = "The stem leans $lean px")
    }

    @Test
    fun `given a bold text, when drawn, then its stem is wider than a regular one`() {
        // Arrange
        val regular = drawnStem(style = plainStyle()) { pixels -> pixels.inkedPixelsInMiddleRow() }

        // Act
        val bold = drawnStem(style = plainStyle(weight = BOLD_WEIGHT)) { pixels -> pixels.inkedPixelsInMiddleRow() }

        // Assert
        assertTrue(actual = bold >= regular * LEAST_BOLD_RATIO, message = "Bold is $bold px, regular $regular px")
    }

    @Test
    fun `given a text with no family, when drawn, then its line is as wide as in the Roboto file`() {
        // Arrange
        val expected = widthInRegularRoboto(text = SAMPLE)

        // Act
        val layout = withDrawnDocument(document = documentOf(textBox(text = SAMPLE))) { scene ->
            scene.textLayoutOf(text = SAMPLE)
        }

        // Assert
        assertEquals(expected = expected, actual = layout.multiParagraph.getLineWidth(lineIndex = 0).roundUp())
    }
}

private fun Float.roundUp(): Int = ceil(this).toInt()
