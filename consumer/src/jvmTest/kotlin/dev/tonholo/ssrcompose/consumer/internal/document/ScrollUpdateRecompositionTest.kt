package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.runtime.mutableStateOf
import dev.tonholo.ssrcompose.consumer.ScreenContent
import dev.tonholo.ssrcompose.consumer.ScreenReports
import dev.tonholo.ssrcompose.consumer.internal.measure.AppComponents
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.shownFrame
import dev.tonholo.ssrcompose.consumer.testing.withTraceCount
import dev.tonholo.ssrcompose.consumer.testing.withDesktopScene
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val SMALL_ROWS = 20
private const val LARGE_ROWS = 40
private const val FIRST_REVISION = 1L
private const val SECOND_REVISION = 2L
private const val UPDATED = "row-updated"
private const val FIRST_SCROLL_PREFIX = "first"
private const val SECOND_SCROLL_PREFIX = "second"
private const val SIBLING_ROWS = 3
private const val MANY_SIBLING_ROWS = 30
private const val SWAPPED_ROWS = 3
private const val ROW_ID_STRIDE = 100

class ScrollUpdateRecompositionTest {
    @Test
    fun `given rows in a scroll, when one row changes, then the work does not grow with the rows`() {
        // Arrange
        val small = RowsProbe()
        val large = RowsProbe()

        // Act
        val smallWork = updateScreen(
            probe = small,
            first = scrollOfRows(count = SMALL_ROWS),
            second = withFirstRowChanged(rows = SMALL_ROWS),
        )
        val largeWork = updateScreen(
            probe = large,
            first = scrollOfRows(count = LARGE_ROWS),
            second = withFirstRowChanged(rows = LARGE_ROWS),
        )

        // Assert
        assertContains(iterable = smallWork.placed, element = UPDATED)
        assertContains(iterable = largeWork.placed, element = UPDATED)
        assertTrue(actual = smallWork.bodies > 0)
        assertTrue(actual = largeWork.bodies > 0)
        assertEquals(expected = smallWork.bodies, actual = largeWork.bodies)
    }

    @Test
    fun `given two scrolls, when one of them changes, then the work does not grow with the rows of the other`() {
        // Arrange
        val many = RowsProbe()
        val original = "$SECOND_SCROLL_PREFIX-${SIBLING_ROWS - 1}"

        // Act
        val fewWork = updateScreen(
            probe = RowsProbe(),
            first = twoScrolls(firstRows = SIBLING_ROWS, secondLastLabel = original),
            second = twoScrolls(firstRows = SIBLING_ROWS, secondLastLabel = UPDATED),
        )
        val manyWork = updateScreen(
            probe = many,
            first = twoScrolls(firstRows = MANY_SIBLING_ROWS, secondLastLabel = original),
            second = twoScrolls(firstRows = MANY_SIBLING_ROWS, secondLastLabel = UPDATED),
        )

        // Assert
        assertContains(iterable = fewWork.placed, element = UPDATED)
        assertContains(iterable = manyWork.placed, element = UPDATED)
        assertTrue(actual = fewWork.bodies > 0)
        assertEquals(expected = fewWork.bodies, actual = manyWork.bodies)
        assertTrue(actual = (many.composed + many.measured).none { it.startsWith(prefix = FIRST_SCROLL_PREFIX) })
    }

    @Test
    fun `given rows on a screen, when only the app bindings change, then the new bindings draw them`() {
        // Arrange
        val original = RowsProbe()
        val replacement = RowsProbe()
        val swapped = AppComponents(bindings = replacement.components.bindings, fonts = original.components.fonts)
        val components = mutableStateOf(value = original.components)
        val shown = shownFrame(revision = FIRST_REVISION, document = scrollOfRows(count = SWAPPED_ROWS))
        val reports = ScreenReports()
        val expected = List(size = SWAPPED_ROWS) { index -> rowLabel(index = index) }

        withDesktopScene { scene ->
            scene.setContent {
                ScreenContent(shown = shown, pending = null, components = components.value, reports = reports)
            }
            scene.settle()

            // Act
            components.value = swapped
            scene.settle()
        }

        // Assert
        assertEquals(expected = expected, actual = replacement.composed.distinct())
    }
}

/** What an update cost: the composable bodies of the consumer that ran, and the labels the scene then placed. */
private class UpdateResult(val bodies: Int, val placed: List<String>)

/** Shows [first], then [second], and returns what the update cost and which rows the scene placed after it. */
private fun updateScreen(probe: RowsProbe, first: ScreenDocument, second: ScreenDocument): UpdateResult =
    withTraceCount(matches = { info -> info.startsWith(prefix = CONSUMER_TRACE) }) { work ->
        val shown = mutableStateOf(value = shownFrame(revision = FIRST_REVISION, document = first))
        withDesktopScene { scene ->
            scene.setContent {
                ScreenContent(
                    shown = shown.value,
                    pending = null,
                    components = probe.components,
                    reports = ScreenReports(),
                )
            }
            scene.settle()
            probe.clear()
            work.reset()

            shown.value = shownFrame(revision = SECOND_REVISION, document = second, held = shown.value.applied)
            scene.settle()
            UpdateResult(bodies = work.value, placed = scene.placedLabels())
        }
    }

private fun withFirstRowChanged(rows: Int): ScreenDocument = scrollOf(
    children = rowsOf(count = rows).mapIndexed { index, row ->
        if (index == 0) row.copy(values = mapOf(LABEL to DataValue.Text(value = UPDATED))) else row
    },
    orientation = DocumentNode.Scroll.Orientation.Vertical,
    content = rows * ROW_SIDE,
)

private fun twoScrolls(firstRows: Int, secondLastLabel: String): ScreenDocument = documentOf(
    scrollOfLabelledRows(id = ROWS_SCROLL_ID, y = 0f, prefix = FIRST_SCROLL_PREFIX, rows = firstRows),
    scrollOfLabelledRows(
        id = ROWS_SCROLL_ID + 1,
        y = VIEWPORT_SIDE,
        prefix = SECOND_SCROLL_PREFIX,
        rows = SIBLING_ROWS,
        lastLabel = secondLastLabel,
    ),
)

private fun scrollOfLabelledRows(
    id: Int,
    y: Float,
    prefix: String,
    rows: Int,
    lastLabel: String? = null,
) = DocumentNode.Scroll(
    id = id,
    x = 0f,
    y = y,
    width = VIEWPORT_SIDE,
    height = VIEWPORT_SIDE,
    orientation = DocumentNode.Scroll.Orientation.Vertical,
    contentWidth = VIEWPORT_SIDE,
    contentHeight = rows * ROW_SIDE,
    children = List(size = rows) { index ->
        val isLast = index == rows - 1
        val label = if (isLast && lastLabel != null) lastLabel else "$prefix-$index"
        componentNode(
            id = id * ROW_ID_STRIDE + index,
            name = ROW,
            values = mapOf(LABEL to DataValue.Text(value = label)),
        ).copy(
            x = 0f,
            y = index * ROW_SIDE,
            width = VIEWPORT_SIDE,
            height = ROW_SIDE,
            maxWidth = VIEWPORT_SIDE,
            maxHeight = ROW_SIDE,
        )
    },
)
