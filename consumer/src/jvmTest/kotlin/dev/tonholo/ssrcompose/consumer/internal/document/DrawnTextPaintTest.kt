package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.inkBounds
import dev.tonholo.ssrcompose.consumer.testing.pixels
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.consumer.testing.textBox
import dev.tonholo.ssrcompose.consumer.testing.withDrawnDocument
import dev.tonholo.ssrcompose.core.document.DocumentColor
import dev.tonholo.ssrcompose.core.document.TextStyleSpec
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

private const val STEM = "I"
private const val LARGE_SIZE_SP = 100f
private const val TEXT_ARGB = 0xC03366CCu

/** Roboto's capital height is 1456 of 2048 units, so 71 px at 100 px, give or take the antialiased edges. */
private val CAPITAL_HEIGHT_PX = 70..73

/** Two steps of an 8 bit channel, which partly covered pixels lose to rounding. */
private const val CHANNEL_TOLERANCE = 2f / 255f

private fun PixelMap.mostOpaque(): Color {
    val bounds = inkBounds()
    return (bounds.left until bounds.right)
        .flatMap { x -> (bounds.top until bounds.bottom).map { y -> this[x, y] } }
        .maxBy { color -> color.alpha }
}

private fun largeStem(style: TextStyleSpec) = documentOf(textBox(text = STEM, style = style.copy(size = LARGE_SIZE_SP)))

class DrawnTextPaintTest {
    @Test
    fun `given a colored text, when drawn, then its ink has that color`() {
        // Arrange
        val document = largeStem(style = plainStyle().copy(color = DocumentColor(argb = TEXT_ARGB)))

        // Act
        val inkColor = withDrawnDocument(document = document) { scene -> scene.pixels().mostOpaque() }

        // Assert
        val expected = Color(color = TEXT_ARGB.toInt())
        assertEquals(expected = expected.red, actual = inkColor.red, absoluteTolerance = CHANNEL_TOLERANCE)
        assertEquals(expected = expected.green, actual = inkColor.green, absoluteTolerance = CHANNEL_TOLERANCE)
        assertEquals(expected = expected.blue, actual = inkColor.blue, absoluteTolerance = CHANNEL_TOLERANCE)
        assertEquals(expected = expected.alpha, actual = inkColor.alpha, absoluteTolerance = CHANNEL_TOLERANCE)
    }

    @Test
    fun `given a text of size 100, when drawn, then its capital is as tall as that size makes it`() {
        // Arrange
        val document = largeStem(style = plainStyle())

        // Act
        val inkHeight = withDrawnDocument(document = document) { scene -> scene.pixels().inkBounds().height }

        // Assert
        assertContains(range = CAPITAL_HEIGHT_PX, value = inkHeight)
    }
}
