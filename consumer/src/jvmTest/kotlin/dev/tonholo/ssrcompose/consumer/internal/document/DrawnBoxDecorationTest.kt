package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.pixels
import dev.tonholo.ssrcompose.consumer.testing.withDrawnDocument
import dev.tonholo.ssrcompose.core.document.Decoration
import dev.tonholo.ssrcompose.core.document.DocumentColor
import dev.tonholo.ssrcompose.core.document.DocumentNode
import kotlin.test.Test
import kotlin.test.assertEquals

private const val BOX_ID = 2
private const val BOX_START = 20
private const val BOX_SIDE = 100
private const val BOX_END = BOX_START + BOX_SIDE
private const val BOX_MIDDLE = BOX_START + BOX_SIDE / 2
private const val BORDER_WIDTH = 8
private const val TOP_START_RADIUS = 10f
private const val TOP_END_RADIUS = 20f
private const val BOTTOM_END_RADIUS = 30f
private const val BOTTOM_START_RADIUS = 40f
private const val PAINTED_STEP = 3
private const val BACKGROUND_ARGB = 0xFFFF0000u
private const val BORDER_ARGB = 0xFF0000FFu
private val BACKGROUND = DocumentColor(argb = BACKGROUND_ARGB)
private val BORDER = Decoration.Border(width = BORDER_WIDTH.toFloat(), color = DocumentColor(argb = BORDER_ARGB))

// A curve of radius r crosses its corner's diagonal at an inset of r * (1 - 1 / sqrt(2)).
private val EMPTY_INSETS = listOf(1, 4, 7, 10)
private val PAINTED_INSETS = EMPTY_INSETS.map { inset -> inset + PAINTED_STEP }

private fun PixelMap.cornerAlphas(insets: List<Int>): List<Float> {
    val [topStart, topEnd, bottomEnd, bottomStart] = insets
    return listOf(
        this[BOX_START + topStart, BOX_START + topStart],
        this[BOX_END - 1 - topEnd, BOX_START + topEnd],
        this[BOX_END - 1 - bottomEnd, BOX_END - 1 - bottomEnd],
        this[BOX_START + bottomStart, BOX_END - 1 - bottomStart],
    ).map { color -> color.alpha }
}

private fun <T> drawnBox(decoration: Decoration, read: (PixelMap) -> T): T {
    val box = DocumentNode.Box(
        id = BOX_ID,
        x = BOX_START.toFloat(),
        y = BOX_START.toFloat(),
        width = BOX_SIDE.toFloat(),
        height = BOX_SIDE.toFloat(),
        decoration = decoration,
    )
    return withDrawnDocument(document = documentOf(box)) { scene -> read(scene.pixels()) }
}

class DrawnBoxDecorationTest {
    @Test
    fun `given a box with a background, when drawn, then its inside has that color`() {
        // Arrange
        val decoration = Decoration(background = BACKGROUND)

        // Act
        val inside = drawnBox(decoration = decoration) { pixels -> pixels[BOX_MIDDLE, BOX_MIDDLE] }

        // Assert
        assertEquals(expected = Color(color = BACKGROUND_ARGB.toInt()), actual = inside)
    }

    @Test
    fun `given a box with a border, when drawn, then its edge has that color up to the border width`() {
        // Arrange
        val decoration = Decoration(background = BACKGROUND, border = BORDER)

        // Act
        val [outerEdge, innerEdge, pastTheEdge] = drawnBox(decoration = decoration) { pixels ->
            listOf(0, BORDER_WIDTH - 1, BORDER_WIDTH).map { inset -> pixels[BOX_START + inset, BOX_MIDDLE] }
        }

        // Assert
        assertEquals(expected = Color(color = BORDER_ARGB.toInt()), actual = outerEdge)
        assertEquals(expected = Color(color = BORDER_ARGB.toInt()), actual = innerEdge)
        assertEquals(expected = Color(color = BACKGROUND_ARGB.toInt()), actual = pastTheEdge)
    }

    @Test
    fun `given a box with rounded corners, when drawn, then each corner is rounded by its own radius`() {
        // Arrange
        val rounded = Decoration.Shape.Rounded(
            topStart = TOP_START_RADIUS,
            topEnd = TOP_END_RADIUS,
            bottomEnd = BOTTOM_END_RADIUS,
            bottomStart = BOTTOM_START_RADIUS,
        )
        val decoration = Decoration(background = BACKGROUND, border = BORDER, shape = rounded)

        // Act
        val [corners, edge, inside] = drawnBox(decoration = decoration) { pixels ->
            Triple(
                first = pixels.cornerAlphas(EMPTY_INSETS) to pixels.cornerAlphas(PAINTED_INSETS),
                second = pixels[BOX_START + 1, BOX_MIDDLE],
                third = pixels[BOX_MIDDLE, BOX_MIDDLE],
            )
        }

        // Assert
        val [outside, painted] = corners
        assertEquals(expected = listOf(0f, 0f, 0f, 0f), actual = outside)
        assertEquals(expected = listOf(1f, 1f, 1f, 1f), actual = painted)
        assertEquals(expected = Color(color = BORDER_ARGB.toInt()), actual = edge)
        assertEquals(expected = Color(color = BACKGROUND_ARGB.toInt()), actual = inside)
    }
}
