package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.ui.unit.LayoutDirection
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.consumer.testing.withDesktopScene
import dev.tonholo.ssrcompose.core.document.DocumentNode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val ROW_COUNT = 1_000
private const val ROWS_PER_VIEWPORT = 10
private const val FIRST_TEXT_ID = 5_000
private const val MIDDLE_ROW = 500
private const val FAR_ROW = 90
private const val SMALL_STEP = 3f
private const val WIDE_SIDE = 100f
private const val WIDE_CONTENT = 1_000f
private const val WIDE_FAR_END = 900f

private val horizontal = DocumentNode.Scroll.Orientation.Horizontal

class ScrollWindowTest {
    @Test
    fun `given a thousand rows, when shown, then every row is in the tree and only the nearest are placed`() {
        // Arrange
        val probe = RowsProbe()

        // Act
        val [inTree, placed] = withDesktopScene { scene ->
            scene.show(document = scrollOfRows(count = ROW_COUNT), probe = probe)
            scene.rows().size to scene.placedLabels()
        }

        // Assert
        assertEquals(expected = ROW_COUNT, actual = inTree)
        assertEquals(expected = labels(indexes = 0 until 2 * ROWS_PER_VIEWPORT), actual = placed)
    }

    @Test
    fun `given a thousand rows, when scrolled to row 500, then rows 490 to 519 are placed at their boxes`() {
        // Arrange
        val probe = RowsProbe()

        // Act
        val [placed, boxes] = withDesktopScene { scene ->
            scene.show(document = scrollOfRows(count = ROW_COUNT), probe = probe)
            scene.scrollBy(delta = MIDDLE_ROW * ROW_SIDE)
            scene.placedLabels() to scene.rows().filter { row -> row.isPlaced }.map { row -> row.y }
        }

        // Assert
        assertEquals(expected = labels(indexes = 490..519), actual = placed)
        assertEquals(expected = (490..519).map { index -> (index - MIDDLE_ROW) * ROW_SIDE }, actual = boxes)
    }

    @Test
    fun `given a scrolled list, when a row ends at the band start or starts at its end, then neither is placed`() {
        // Arrange
        val probe = RowsProbe()
        val offsetRows = 50

        // Act
        val placed = withDesktopScene { scene ->
            scene.show(document = scrollOfRows(count = ROW_COUNT), probe = probe)
            scene.scrollBy(delta = offsetRows * ROW_SIDE)
            scene.placedLabels()
        }

        // Assert
        assertEquals(expected = labels(indexes = 40..69), actual = placed)
    }

    @Test
    fun `given a thousand rows, when the container scrolls to the end, then the last rows are placed`() {
        // Arrange
        val probe = RowsProbe()

        // Act
        val placed = withDesktopScene { scene ->
            scene.show(document = scrollOfRows(count = ROW_COUNT), probe = probe)
            scene.scrollBy(delta = ROW_COUNT * ROW_SIDE)
            scene.placedLabels()
        }

        // Assert
        assertEquals(expected = labels(indexes = 980..999), actual = placed)
    }

    @Test
    fun `given a horizontal scroll, when shown and scrolled, then the band follows x`() {
        // Arrange
        val probe = RowsProbe()

        // Act
        val [atStart, scrolled] = withDesktopScene { scene ->
            scene.show(document = scrollOfRows(count = ROW_COUNT, orientation = horizontal), probe = probe)
            val atStart = scene.placedLabels()
            scene.scrollBy(delta = MIDDLE_ROW * ROW_SIDE, vertical = false)
            atStart to scene.placedLabels()
        }

        // Assert
        assertEquals(expected = labels(indexes = 0 until 2 * ROWS_PER_VIEWPORT), actual = atStart)
        assertEquals(expected = labels(indexes = 490..519), actual = scrolled)
    }

    @Test
    fun `given a right to left scroll at its start, when shown, then the children at the right end are placed`() {
        // Arrange
        val probe = RowsProbe()

        // Act
        val [placed, shownAt] = withDesktopScene { scene ->
            scene.show(document = wideScroll(), probe = probe, layoutDirection = LayoutDirection.Rtl)
            scene.placedLabels() to scene.row(index = 2).x
        }

        // Assert
        assertEquals(expected = listOf(rowLabel(index = 2)), actual = placed)
        assertEquals(expected = 0f, actual = shownAt)
    }

    @Test
    fun `given a right to left scroll, when scrolled to its far end, then the children at the left end are placed`() {
        // Arrange
        val probe = RowsProbe()

        // Act
        val [placed, shownAt] = withDesktopScene { scene ->
            scene.show(document = wideScroll(), probe = probe, layoutDirection = LayoutDirection.Rtl)
            scene.scrollBy(delta = WIDE_FAR_END, vertical = false)
            scene.placedLabels() to scene.row(index = 0).x
        }

        // Assert
        assertEquals(expected = listOf(rowLabel(index = 0)), actual = placed)
        assertEquals(expected = 0f, actual = shownAt)
    }

    @Test
    fun `given content that fits its viewport, when shown, then every child is placed`() {
        // Arrange
        val probe = RowsProbe()

        // Act
        val placed = withDesktopScene { scene ->
            scene.show(document = scrollOfRows(count = ROWS_PER_VIEWPORT), probe = probe)
            scene.placedLabels()
        }

        // Assert
        assertEquals(expected = labels(indexes = 0 until ROWS_PER_VIEWPORT), actual = placed)
    }

    @Test
    fun `given children out of order, when shown, then each is placed exactly when its box meets the band`() {
        // Arrange
        val probe = RowsProbe()

        // Act
        val placed = withDesktopScene { scene ->
            scene.show(document = outOfOrderScroll(), probe = probe)
            scene.placedLabels()
        }

        // Assert
        assertEquals(expected = labels(indexes = listOf(1, 3, 4)), actual = placed)
    }

    @Test
    fun `given children out of order, when scrolled, then each is placed exactly when its box meets the band`() {
        // Arrange
        val probe = RowsProbe()
        val offset = 300f

        // Act
        val placed = withDesktopScene { scene ->
            scene.show(document = outOfOrderScroll(), probe = probe)
            scene.scrollBy(delta = offset)
            scene.placedLabels()
        }

        // Assert
        assertEquals(expected = labels(indexes = listOf(0)), actual = placed)
    }

    @Test
    fun `given a thousand rows with text, when a scroll step is taken, then nothing recomposes or measures again`() {
        // Arrange
        val probe = RowsProbe()
        val document = scrollOfRowsWithText()

        var recompositions = 0L

        // Act
        withDesktopScene { scene ->
            scene.show(document = document, probe = probe)
            assertEquals(expected = ROW_COUNT, actual = probe.composed.size)
            assertEquals(expected = ROW_COUNT, actual = probe.fonts.size)
            probe.clear()
            recompositions = recompositionCount()
            scene.scrollBy(delta = MIDDLE_ROW * ROW_SIDE)
            recompositions = recompositionCount() - recompositions
        }

        // Assert
        assertEquals(expected = 0L, actual = recompositions)
        assertTrue(actual = probe.composed.isEmpty())
        assertTrue(actual = probe.fonts.isEmpty())
        assertTrue(actual = probe.measured.isEmpty())
    }

    @Test
    fun `given texts in a scroll, when a step places no new row, then no text is measured again`() {
        // Arrange
        val probe = RowsProbe()

        // Act
        withDesktopScene { scene ->
            scene.show(document = scrollOfRowsWithText(), probe = probe)
            scene.scrollBy(delta = SMALL_STEP)
            val measuredOnShow = probe.textSizesResolved
            probe.clear()
            scene.scrollBy(delta = SMALL_STEP)

            // Assert
            assertTrue(actual = measuredOnShow > 0)
            assertEquals(expected = 0, actual = probe.textSizesResolved)
        }
    }

    @Test
    fun `given a far component, when it enters the band, leaves and enters again, then it keeps its state`() {
        // Arrange
        val probe = RowsProbe()
        val label = rowLabel(index = FAR_ROW)
        val tenViewports = 10 * VIEWPORT_SIDE

        // Act
        val placedAtLastEntry = withDesktopScene { scene ->
            scene.show(document = scrollOfRows(count = ROW_COUNT), probe = probe)
            scene.scrollBy(delta = tenViewports)
            scene.scrollBy(delta = -tenViewports)
            scene.scrollBy(delta = tenViewports)
            scene.placedLabels()
        }

        // Assert
        assertTrue(actual = label in placedAtLastEntry)
        assertEquals(expected = 1, actual = probe.composed.count { composed -> composed == label })
        assertEquals(expected = 1, actual = probe.remembered.getValue(key = label).distinct().size)
    }

    @Test
    fun `given rows scrolled down and back, when placed again, then they sit in the tree in document order`() {
        // Arrange
        val probe = RowsProbe()

        // Act
        val placed = withDesktopScene { scene ->
            scene.show(document = scrollOfRows(count = ROW_COUNT), probe = probe)
            scene.scrollBy(delta = MIDDLE_ROW * ROW_SIDE)
            scene.scrollBy(delta = -MIDDLE_ROW * ROW_SIDE)
            scene.placedLabels()
        }

        // Assert
        assertEquals(expected = labels(indexes = 0 until 2 * ROWS_PER_VIEWPORT), actual = placed)
    }
}

private fun scrollOfRowsWithText() = scrollOf(
    children = (0 until ROW_COUNT).flatMap { index ->
        listOf(
            rowNode(index = index, x = 0f, y = index * ROW_SIDE, width = ROW_SIDE, height = ROW_SIDE),
            DocumentNode.Text(
                id = FIRST_TEXT_ID + index,
                x = ROW_SIDE,
                y = index * ROW_SIDE,
                width = ROW_SIDE,
                height = ROW_SIDE,
                text = rowLabel(index = index),
                style = plainStyle(family = rowLabel(index = index)),
            ),
        )
    },
    orientation = DocumentNode.Scroll.Orientation.Vertical,
    content = ROW_COUNT * ROW_SIDE,
)

private fun labels(indexes: Iterable<Int>) = indexes.map { index -> rowLabel(index = index) }

private fun wideScroll() = scrollOf(
    children = listOf(0f, 450f, WIDE_FAR_END).mapIndexed { index, x ->
        rowNode(index = index, x = x, y = 0f, width = WIDE_SIDE, height = WIDE_SIDE)
    },
    orientation = horizontal,
    content = WIDE_CONTENT,
)

private fun outOfOrderScroll() = scrollOf(
    children = listOf(300f, 0f, 900f, 50f, 150f).mapIndexed { index, y ->
        rowNode(index = index, x = 0f, y = y, width = VIEWPORT_SIDE, height = ROW_SIDE)
    },
    orientation = DocumentNode.Scroll.Orientation.Vertical,
    content = WIDE_CONTENT,
)
