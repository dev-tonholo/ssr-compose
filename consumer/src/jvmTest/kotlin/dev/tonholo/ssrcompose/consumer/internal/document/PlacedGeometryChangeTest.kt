package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.roundToIntRect
import dev.tonholo.ssrcompose.consumer.ScreenContent
import dev.tonholo.ssrcompose.consumer.ScreenReports
import dev.tonholo.ssrcompose.consumer.testing.shownFrame
import dev.tonholo.ssrcompose.consumer.testing.withDesktopScene
import dev.tonholo.ssrcompose.core.document.DocumentNode
import kotlin.test.Test
import kotlin.test.assertEquals

private const val CONTAINER_WIDTH_DP = 300f
private const val CONTAINER_HEIGHT_DP = 100f
private const val CHILD_WIDTH_DP = 40f
private const val CHILD_HEIGHT_DP = 30f
private const val GROWTH_DP = 10f
private const val FIRST_ID = 1
private const val MIDDLE_ID = 2
private const val LAST_ID = 3
private const val ADDED_ID = 4
private const val FIRST_X_DP = 0f
private const val MIDDLE_X_DP = 50f
private const val LAST_X_DP = 100f
private const val ADDED_X_DP = 75f
private const val SHIFTED_LAST_X_DP = 150f
private const val ROWS = 1_000
private const val FIRST_REVISION = 1L
private const val SECOND_REVISION = 2L
private const val NEAR_FIRST_BAND_END_ROW = 18
private const val SCROLL_STEP_PX = 300f
private const val SCROLLED_BAND_START_ROW = 19
private const val SCROLLED_BAND_END_ROW = 48

class PlacedGeometryChangeTest {
    @Test
    fun `given a box of three children, when the middle one grows, then it has its new size and position`() {
        // Arrange
        val nodes = mutableStateOf(value = listOf(child(id = FIRST_ID, x = FIRST_X_DP), middle(), last()))
        val bounds = mutableMapOf<Int, IntRect>()
        val grown = middle(width = CHILD_WIDTH_DP + GROWTH_DP, height = CHILD_HEIGHT_DP + GROWTH_DP)

        withDesktopScene { scene ->
            scene.setContent { PlacedBox(nodes = nodes.value, bounds = bounds) }
            scene.render().close()

            // Act
            nodes.value = listOf(child(id = FIRST_ID, x = FIRST_X_DP), grown, last())
            scene.render().close()
        }

        // Assert
        assertEquals(expected = boxOf(node = grown), actual = bounds[MIDDLE_ID])
    }

    @Test
    fun `given a box of children, when one is added, one removed and two swap, then each is at its document box`() {
        // Arrange
        val withAdded = listOf(
            child(id = FIRST_ID, x = FIRST_X_DP),
            child(id = ADDED_ID, x = MIDDLE_X_DP),
            child(id = MIDDLE_ID, x = LAST_X_DP),
            child(id = LAST_ID, x = SHIFTED_LAST_X_DP),
        )
        val withoutFirst = withAdded.drop(n = 1).mapIndexed { index, node -> node.copy(x = index * MIDDLE_X_DP) }
        val swapped = listOf(
            withoutFirst[1].copy(x = withoutFirst[0].x),
            withoutFirst[0].copy(x = withoutFirst[1].x),
            withoutFirst[2],
        )
        val nodes = mutableStateOf(value = listOf(child(id = FIRST_ID, x = FIRST_X_DP), middle(), last()))
        val bounds = mutableMapOf<Int, IntRect>()
        val seen = mutableListOf<Map<Int, IntRect?>>()

        // Act
        withDesktopScene { scene ->
            scene.setContent { PlacedBox(nodes = nodes.value, bounds = bounds) }
            scene.render().close()
            listOf(withAdded, withoutFirst, swapped).forEach { document ->
                nodes.value = document
                scene.render().close()
                seen += document.associate { node -> node.id to bounds[node.id] }
            }
        }

        // Assert
        val expected: List<Map<Int, IntRect?>> = listOf(withAdded, withoutFirst, swapped).map { document ->
            document.associate { node -> node.id to boxOf(node = node) }
        }
        assertEquals(expected = expected, actual = seen)
    }

    @Test
    fun `given a thousand rows, when a document shifts rows down, then the band follows the new boxes and a scroll`() {
        // Arrange
        val probe = RowsProbe()
        val shown = mutableStateOf(value = shownFrame(revision = FIRST_REVISION, document = scrollOfRows(count = ROWS)))
        val shifted = scrollOf(
            children = rowsOf(count = ROWS).mapIndexed { index, row ->
                if (index == 0) row else row.copy(y = row.y + ROW_SIDE)
            },
            orientation = DocumentNode.Scroll.Orientation.Vertical,
            content = (ROWS + 1) * ROW_SIDE,
        )

        var placedAtTop = emptyList<String>()
        var secondRowTop = 0f
        var placedAfterScroll = emptyList<String>()

        // Act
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
            shown.value = shownFrame(revision = SECOND_REVISION, document = shifted, held = shown.value.applied)
            scene.settle()
            placedAtTop = scene.placedLabels()
            secondRowTop = scene.row(index = 1).y
            scene.scrollBy(delta = SCROLL_STEP_PX)
            placedAfterScroll = scene.placedLabels()
        }

        // Assert
        assertEquals(expected = 2 * ROW_SIDE, actual = secondRowTop)
        assertEquals(expected = labels(range = 0..NEAR_FIRST_BAND_END_ROW), actual = placedAtTop)
        assertEquals(
            expected = labels(range = SCROLLED_BAND_START_ROW..SCROLLED_BAND_END_ROW),
            actual = placedAfterScroll,
        )
    }
}

private fun labels(range: IntRange) = range.map { index -> rowLabel(index = index) }

private fun child(id: Int, x: Float, width: Float = CHILD_WIDTH_DP, height: Float = CHILD_HEIGHT_DP) =
    DocumentNode.Box(id = id, x = x, y = 0f, width = width, height = height, children = emptyList())

private fun middle(width: Float = CHILD_WIDTH_DP, height: Float = CHILD_HEIGHT_DP) =
    child(id = MIDDLE_ID, x = MIDDLE_X_DP, width = width, height = height)

private fun last() = child(id = LAST_ID, x = LAST_X_DP)

private fun boxOf(node: DocumentNode) = IntRect(
    left = node.x.toInt(),
    top = node.y.toInt(),
    right = (node.x + node.width).toInt(),
    bottom = (node.y + node.height).toInt(),
)

@Composable
private fun PlacedBox(nodes: List<DocumentNode>, bounds: MutableMap<Int, IntRect>) {
    PlacedNodes(
        nodes = nodes,
        width = CONTAINER_WIDTH_DP,
        height = CONTAINER_HEIGHT_DP,
        drawing = object : NodeDrawing {
            @Composable
            override fun Draw(node: DocumentNode) {
                NodeBox(
                    modifier = Modifier.onGloballyPositioned { coordinates ->
                        bounds[node.id] = coordinates.boundsInRoot().roundToIntRect()
                    },
                ) {}
            }
        },
    )
}
