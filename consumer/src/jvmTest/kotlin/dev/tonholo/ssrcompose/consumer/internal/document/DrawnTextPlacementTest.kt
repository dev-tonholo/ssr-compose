package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.ui.unit.IntRect
import dev.tonholo.ssrcompose.consumer.testing.ROOT_SIDE_DP
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.inkBounds
import dev.tonholo.ssrcompose.consumer.testing.pixels
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.consumer.testing.textBox
import dev.tonholo.ssrcompose.consumer.testing.textLayoutOf
import dev.tonholo.ssrcompose.consumer.testing.withDrawnDocument
import dev.tonholo.ssrcompose.core.document.TextStyleSpec
import kotlin.test.Test
import kotlin.test.assertEquals

private const val WORD = "HIH"
private const val THREE_LINES = "One\nTwo\nThree"
private const val LINE_HEIGHT_SP = 150f
private const val LINE_HEIGHT_TEXT_SIZE_SP = 100f
private const val PIXEL_TOLERANCE = 0.5f
private const val TALL_BOX_HEIGHT = 500f
private const val SIDE_BEARING_TOLERANCE_PX = 3f

private fun inkOfWord(align: TextStyleSpec.Align): IntRect {
    val text = textBox(text = WORD, style = plainStyle().copy(align = align))
    return withDrawnDocument(document = documentOf(text)) { scene -> scene.pixels().inkBounds() }
}

class DrawnTextPlacementTest {
    @Test
    fun `given a centered text, when drawn, then its ink is in the middle of its box`() {
        // Arrange
        val align = TextStyleSpec.Align.Center

        // Act
        val ink = inkOfWord(align = align)

        // Assert
        assertEquals(
            expected = ROOT_SIDE_DP / 2,
            actual = (ink.left + ink.right) / 2f,
            absoluteTolerance = SIDE_BEARING_TOLERANCE_PX,
        )
    }

    @Test
    fun `given an end aligned text, when drawn, then its ink ends at the end of its box`() {
        // Arrange
        val align = TextStyleSpec.Align.End

        // Act
        val ink = inkOfWord(align = align)

        // Assert
        assertEquals(
            expected = ROOT_SIDE_DP,
            actual = ink.right.toFloat(),
            absoluteTolerance = SIDE_BEARING_TOLERANCE_PX,
        )
    }

    @Test
    fun `given a text with a line height, when drawn, then its baselines are that far apart`() {
        // Arrange
        val style = plainStyle().copy(size = LINE_HEIGHT_TEXT_SIZE_SP, lineHeight = LINE_HEIGHT_SP)
        val text = textBox(text = THREE_LINES, style = style, height = TALL_BOX_HEIGHT)

        // Act
        val layout = withDrawnDocument(document = documentOf(text)) { scene ->
            scene.textLayoutOf(text = THREE_LINES)
        }

        // Assert
        assertEquals(
            expected = LINE_HEIGHT_SP,
            actual = layout.getLineBaseline(lineIndex = 2) - layout.getLineBaseline(lineIndex = 1),
            absoluteTolerance = PIXEL_TOLERANCE,
        )
    }
}
