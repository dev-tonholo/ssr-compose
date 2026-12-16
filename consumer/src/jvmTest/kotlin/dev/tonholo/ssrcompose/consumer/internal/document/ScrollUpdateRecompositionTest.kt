package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.runtime.mutableStateOf
import dev.tonholo.ssrcompose.consumer.ScreenContent
import dev.tonholo.ssrcompose.consumer.ScreenReports
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.shownFrame
import dev.tonholo.ssrcompose.consumer.testing.withDesktopScene
import dev.tonholo.ssrcompose.consumer.testing.withTraceCount
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import kotlin.test.Test
import kotlin.test.assertEquals

private const val SMALL_ROWS = 20
private const val LARGE_ROWS = 40
private const val FIRST_REVISION = 1L
private const val SECOND_REVISION = 2L
private const val UPDATED = "updated"
private const val FIRST_SCROLL_ID = 2
private const val SECOND_SCROLL_ID = 3
private const val BOX_ID_STRIDE = 100
private val NAMED_DOCUMENT_COMPOSABLE =
    Regex(pattern = """dev\.tonholo\.ssrcompose\.consumer\.internal\.document\.\w+ \(.*""")

private val SCROLLED_NODES =
    Regex(pattern = """dev\.tonholo\.ssrcompose\.consumer\.internal\.document\.ScrolledNodes \(.*""")

class ScrollUpdateRecompositionTest {
    @Test
    fun `given rows in a scroll, when one row changes, then the drawing work does not grow with the row count`() {
        // Arrange
        val smallCount = countDrawingWorkOnLastRowUpdate(rows = SMALL_ROWS)

        // Act
        val largeCount = countDrawingWorkOnLastRowUpdate(rows = LARGE_ROWS)

        // Assert
        assertEquals(expected = smallCount, actual = largeCount)
    }

    @Test
    fun `given two scrolls, when one of them changes, then only that scroll draws its children again`() {
        // Arrange
        val first = twoScrolls(secondBoxes = 3)
        val shown = mutableStateOf(value = shownFrame(revision = FIRST_REVISION, document = first))

        withTraceCount(matches = SCROLLED_NODES::matches) { scrolledNodes ->
            withDesktopScene { scene ->
                scene.setContent {
                    ScreenContent(
                        shown = shown.value,
                        pending = null,
                        components = RowsProbe().components,
                        reports = ScreenReports(),
                    )
                }
                scene.settle()
                scrolledNodes.reset()

                // Act
                shown.value = shownFrame(
                    revision = SECOND_REVISION,
                    document = twoScrolls(secondBoxes = 4),
                    held = shown.value.applied,
                )
                scene.settle()

                // Assert
                assertEquals(expected = 1, actual = scrolledNodes.value)
            }
        }
    }
}

private fun twoScrolls(secondBoxes: Int): ScreenDocument = documentOf(
    scrollOfBoxes(id = FIRST_SCROLL_ID, y = 0f, boxes = 3),
    scrollOfBoxes(id = SECOND_SCROLL_ID, y = VIEWPORT_SIDE, boxes = secondBoxes),
)

private fun scrollOfBoxes(id: Int, y: Float, boxes: Int) = DocumentNode.Scroll(
    id = id,
    x = 0f,
    y = y,
    width = VIEWPORT_SIDE,
    height = VIEWPORT_SIDE,
    orientation = DocumentNode.Scroll.Orientation.Vertical,
    contentWidth = VIEWPORT_SIDE,
    contentHeight = boxes * ROW_SIDE,
    children = List(size = boxes) { index ->
        DocumentNode.Box(
            id = id * BOX_ID_STRIDE + index,
            x = 0f,
            y = index * ROW_SIDE,
            width = VIEWPORT_SIDE,
            height = ROW_SIDE,
        )
    },
)

private fun countDrawingWorkOnLastRowUpdate(rows: Int): Int {
    val probe = RowsProbe()
    val first = scrollOfRows(count = rows)
    val shown = mutableStateOf(value = shownFrame(revision = FIRST_REVISION, document = first))
    return withTraceCount(matches = NAMED_DOCUMENT_COMPOSABLE::matches) { drawingWork ->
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
            drawingWork.reset()

            shown.value = shownFrame(
                revision = SECOND_REVISION,
                document = withLastRowChanged(rows = rows),
                held = shown.value.applied,
            )
            scene.settle()
            drawingWork.value
        }
    }
}

private fun withLastRowChanged(rows: Int): ScreenDocument = scrollOf(
    children = rowsOf(count = rows).mapIndexed { index, row ->
        if (index == rows - 1) row.copy(values = mapOf(LABEL to DataValue.Text(value = UPDATED))) else row
    },
    orientation = DocumentNode.Scroll.Orientation.Vertical,
    content = rows * ROW_SIDE,
)
