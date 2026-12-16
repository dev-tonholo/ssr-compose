package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.testing.withDesktopScene
import dev.tonholo.ssrcompose.core.document.DocumentNode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val ROW_COUNT = 400
private const val PHONE_DENSITY = 2.625f
private const val SMALL_PHONE_DENSITY = 1.5f
private const val PHONE_ROW_SIDE = 7.3f
private const val SMALL_PHONE_ROW_SIDE = 3f
private const val SCROLL_STEP_PX = 1_000f
private const val FAR_END_PX = 100_000f
private const val ROUNDED_BAND_START_SCROLL_PX = 1_050f
private const val ROW_CROSSING_BAND_START = 199

private val vertical = DocumentNode.Scroll.Orientation.Vertical
private val horizontal = DocumentNode.Scroll.Orientation.Horizontal

class ScrollWindowDensityTest {
    @Test
    fun `given rows that round at a phone density, when shown, then the rows meeting the band in px are placed`() {
        // Arrange
        val scroll = RowsScroll(density = PHONE_DENSITY, side = PHONE_ROW_SIDE, orientation = vertical)

        // Act
        val result = scroll.run {}

        // Assert
        assertEquals(expected = result.expected, actual = result.placed)
        assertTrue(actual = result.placed.size < ROW_COUNT)
    }

    @Test
    fun `given rows that round at a phone density, when scrolled, then the rows meeting the band in px are placed`() {
        // Arrange
        val scroll = RowsScroll(density = PHONE_DENSITY, side = PHONE_ROW_SIDE, orientation = vertical)

        // Act
        val result = scroll.run { scene ->
            scene.scrollBy(delta = SCROLL_STEP_PX)
        }

        // Assert
        assertEquals(expected = result.expected, actual = result.placed)
        assertTrue(actual = result.placed.size < ROW_COUNT)
    }

    @Test
    fun `given rows rounding at a small density, when shown, then the rows meeting the band in px are placed`() {
        // Arrange
        val scroll = RowsScroll(density = SMALL_PHONE_DENSITY, side = SMALL_PHONE_ROW_SIDE, orientation = vertical)

        // Act
        val result = scroll.run {}

        // Assert
        assertEquals(expected = result.expected, actual = result.placed)
        assertTrue(actual = result.placed.size < ROW_COUNT)
    }

    @Test
    fun `given rows rounding at a small density, when scrolled, then the rows meeting the band in px are placed`() {
        // Arrange
        val scroll = RowsScroll(density = SMALL_PHONE_DENSITY, side = SMALL_PHONE_ROW_SIDE, orientation = vertical)

        // Act
        val result = scroll.run { scene -> scene.scrollBy(delta = SCROLL_STEP_PX) }

        // Assert
        assertEquals(expected = result.expected, actual = result.placed)
        assertTrue(actual = result.placed.size < ROW_COUNT)
    }

    @Test
    fun `given a row ending one px past the band start, when scrolled there, then it is placed`() {
        // Arrange
        val scroll = RowsScroll(density = SMALL_PHONE_DENSITY, side = SMALL_PHONE_ROW_SIDE, orientation = vertical)

        // Act
        val result = scroll.run { scene -> scene.scrollBy(delta = ROUNDED_BAND_START_SCROLL_PX) }

        // Assert
        assertEquals(expected = result.expected, actual = result.placed)
        assertTrue(actual = rowLabel(index = ROW_CROSSING_BAND_START) in result.placed)
    }

    @Test
    fun `given a horizontal scroll at a phone density, when scrolled, then the rows meeting the band are placed`() {
        // Arrange
        val scroll = RowsScroll(density = PHONE_DENSITY, side = PHONE_ROW_SIDE, orientation = horizontal)

        // Act
        val result = scroll.run { scene ->
            scene.scrollBy(delta = SCROLL_STEP_PX, vertical = false)
        }

        // Assert
        assertEquals(expected = result.expected, actual = result.placed)
        assertTrue(actual = result.placed.size < ROW_COUNT)
    }

    @Test
    fun `given a right to left scroll at a phone density, when shown, then the rows meeting the band are placed`() {
        // Arrange
        val scroll = RowsScroll(
            density = PHONE_DENSITY,
            side = PHONE_ROW_SIDE,
            orientation = horizontal,
            direction = LayoutDirection.Rtl,
        )

        // Act
        val result = scroll.run {}

        // Assert
        assertEquals(expected = result.expected, actual = result.placed)
        assertTrue(actual = result.placed.size < ROW_COUNT)
    }

    @Test
    fun `given a right to left scroll at a phone density, when scrolled, then the rows meeting the band are placed`() {
        // Arrange
        val scroll = RowsScroll(
            density = PHONE_DENSITY,
            side = PHONE_ROW_SIDE,
            orientation = horizontal,
            direction = LayoutDirection.Rtl,
        )

        // Act
        val result = scroll.run { scene ->
            scene.scrollBy(delta = SCROLL_STEP_PX, vertical = false)
        }

        // Assert
        assertEquals(expected = result.expected, actual = result.placed)
        assertTrue(actual = result.placed.size < ROW_COUNT)
    }

    @Test
    fun `given a right to left scroll at phone density, when at its end, then the rows meeting the band are placed`() {
        // Arrange
        val scroll = RowsScroll(
            density = PHONE_DENSITY,
            side = PHONE_ROW_SIDE,
            orientation = horizontal,
            direction = LayoutDirection.Rtl,
        )

        // Act
        val result = scroll.run { scene ->
            scene.scrollBy(delta = FAR_END_PX, vertical = false)
        }

        // Assert
        assertEquals(expected = result.expected, actual = result.placed)
        assertTrue(actual = result.placed.size < ROW_COUNT)
    }
}

private class Placement(val placed: List<String>, val expected: List<String>)

/** [ROW_COUNT] rows of [side] dp along the axis of a scroll that shows [VIEWPORT_SIDE] dp, drawn at [density]. */
private class RowsScroll(
    private val density: Float,
    private val side: Float,
    private val orientation: DocumentNode.Scroll.Orientation,
    private val direction: LayoutDirection = LayoutDirection.Ltr,
) {
    private val isVertical = orientation == vertical
    private val rows = (0 until ROW_COUNT).map { index ->
        if (isVertical) {
            rowNode(index = index, x = 0f, y = index * side, width = VIEWPORT_SIDE, height = side)
        } else {
            rowNode(index = index, x = index * side, y = 0f, width = side, height = VIEWPORT_SIDE)
        }
    }
    private val document = scrollOf(children = rows, orientation = orientation, content = ROW_COUNT * side)

    /** Shows the rows, lets [scrolling] move them, then reports what is placed and what should be. */
    fun run(scrolling: (ImageComposeScene) -> Unit): Placement =
        withDesktopScene(density = density) { scene ->
            scene.show(document = document, probe = RowsProbe(), layoutDirection = direction, density = density)
            scrolling(scene)
            scene.placedAndExpected()
        }

    /** What is placed, and what meets the band of one viewport each side when each box is rounded to px. */
    private fun ImageComposeScene.placedAndExpected(): Placement {
        val position = scrollPosition(vertical = isVertical)
        val contentPx = with(Density(density = density)) { (ROW_COUNT * side).dp.roundToPx() }
        val mirrored = !isVertical && direction == LayoutDirection.Rtl
        val visibleStart = if (mirrored) contentPx - position.viewport - position.offset else position.offset
        val bandStart = visibleStart - position.viewport
        val bandEnd = visibleStart + 2 * position.viewport
        val expected = with(Density(density = density)) {
            rows.indices.filter { index ->
                val node = rows[index]
                val start = (if (isVertical) node.y else node.x).dp.roundToPx()
                val end = start + (if (isVertical) node.height else node.width).dp.roundToPx()
                end > bandStart && start < bandEnd
            }.map { index -> rowLabel(index = index) }
        }
        return Placement(placed = placedLabels(), expected = expected)
    }
}
