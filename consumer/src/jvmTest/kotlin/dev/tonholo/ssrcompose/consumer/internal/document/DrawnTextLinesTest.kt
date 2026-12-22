package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.ui.text.TextLayoutResult
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.inkBounds
import dev.tonholo.ssrcompose.consumer.testing.pixels
import dev.tonholo.ssrcompose.consumer.testing.textBox
import dev.tonholo.ssrcompose.consumer.testing.textLayoutOf
import dev.tonholo.ssrcompose.consumer.testing.withDrawnDocument
import dev.tonholo.ssrcompose.core.document.DocumentNode
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val NARROW_WIDTH = 100f
private const val SHORT_HEIGHT = 30f
private val LONG_TEXT = "The producer sends a text that is far longer than its box. ".repeat(n = 100)

private fun drawnLayout(maxLines: Int, overflow: DocumentNode.Text.Overflow): TextLayoutResult {
    val text = textBox(text = LONG_TEXT, width = NARROW_WIDTH).copy(maxLines = maxLines, overflow = overflow)
    return withDrawnDocument(document = documentOf(text)) { scene -> scene.textLayoutOf(text = LONG_TEXT) }
}

class DrawnTextLinesTest {
    @Test
    fun `given a long text of one line with an ellipsis, when drawn, then its one line ends in an ellipsis`() {
        // Arrange
        val maxLines = 1

        // Act
        val layout = drawnLayout(maxLines = maxLines, overflow = DocumentNode.Text.Overflow.Ellipsis)

        // Assert
        assertEquals(expected = maxLines, actual = layout.lineCount)
        assertTrue(actual = layout.isLineEllipsized(lineIndex = 0))
    }

    @Test
    fun `given a long text of two clipped lines, when drawn, then it shows two lines and no ellipsis`() {
        // Arrange
        val maxLines = 2

        // Act
        val layout = drawnLayout(maxLines = maxLines, overflow = DocumentNode.Text.Overflow.Clip)

        // Assert
        assertEquals(expected = maxLines, actual = layout.lineCount)
        assertFalse(actual = layout.isLineEllipsized(lineIndex = maxLines - 1))
    }

    @Test
    fun `given a clipped text taller than its box, when drawn, then there is ink in the box and none below it`() {
        // Arrange
        val text = textBox(text = LONG_TEXT, width = NARROW_WIDTH, height = SHORT_HEIGHT)
        val document = documentOf(text.copy(overflow = DocumentNode.Text.Overflow.Clip))

        // Act
        val ink = withDrawnDocument(document = document) { scene -> scene.pixels().inkBounds() }

        // Assert
        assertContains(range = 1..SHORT_HEIGHT.toInt(), value = ink.bottom)
    }
}
