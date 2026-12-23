package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntRect
import dev.tonholo.ssrcompose.consumer.ScreenContent
import dev.tonholo.ssrcompose.consumer.ScreenReports
import dev.tonholo.ssrcompose.consumer.testing.shownFrame
import dev.tonholo.ssrcompose.consumer.testing.withDesktopScene
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val GROWTH_DP = 10f
private const val ADDED_ID = 4
private const val SHIFTED_LAST_X_DP = 150f
private const val SCROLL_STEP_PX = 300f
private const val FAR_SCROLL_PX = 3_500f
private const val ROTATION_ROWS = 300
private const val LEAD_DP = 50f

class PlacedGeometryChangeTest {
    @Test
    fun `given a box of three children, when the middle one grows, then it has its new size and position`() {
        // Arrange
        val nodes = mutableStateOf(value = trio())
        val bounds = mutableMapOf<Int, IntRect>()
        val grown = trio(middleWidth = TRIO_BOX_WIDTH_DP + GROWTH_DP, middleHeight = TRIO_BOX_HEIGHT_DP + GROWTH_DP)

        withDesktopScene { scene ->
            scene.setContent { PlacedBox(nodes = nodes.value, bounds = bounds) }
            scene.render().close()

            // Act
            nodes.value = grown
            scene.render().close()
        }

        // Assert
        assertEquals(expected = boxOf(node = grown[1]), actual = bounds[TRIO_MIDDLE_ID])
    }

    @Test
    fun `given a box of children, when one is added, one removed and two swap, then each is at its document box`() {
        // Arrange
        val withAdded = listOf(
            trioBox(id = TRIO_FIRST_ID, x = TRIO_FIRST_X_DP),
            trioBox(id = ADDED_ID, x = TRIO_MIDDLE_X_DP),
            trioBox(id = TRIO_MIDDLE_ID, x = TRIO_LAST_X_DP),
            trioBox(id = TRIO_LAST_ID, x = SHIFTED_LAST_X_DP),
        )
        val withoutFirst = withAdded.drop(n = 1).mapIndexed { index, node -> node.copy(x = index * TRIO_MIDDLE_X_DP) }
        val swapped = listOf(
            withoutFirst[1].copy(x = withoutFirst[0].x),
            withoutFirst[0].copy(x = withoutFirst[1].x),
            withoutFirst[2],
        )
        val nodes = mutableStateOf(value = trio())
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
    fun `given a thousand rows, when rows move across the near band at a fixed size, then the band follows them`() {
        // Arrange
        val probe = RowsProbe()
        val documents = listOf(scrollOfRows(count = THOUSAND_ROWS), rotatedRows())
        val shown = mutableStateOf(value = shownFrame(revision = FIRST_SHOWN_REVISION, document = documents.first()))
        var bandAtTop = emptyList<String>()
        var movedRowTop = 0f
        var bandAfterScroll = emptyList<String>()
        var offset = 0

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
            shown.value = shownFrame(
                revision = SECOND_SHOWN_REVISION,
                document = documents.last(),
                held = shown.value.applied,
            )
            scene.settle()
            bandAtTop = scene.placedLabels()
            movedRowTop = scene.row(index = THOUSAND_ROWS - ROTATION_ROWS).y
            scene.scrollBy(delta = FAR_SCROLL_PX)
            offset = scene.scrollPosition().offset
            bandAfterScroll = scene.placedLabels()
        }

        // Assert
        assertEquals(expected = labelsNear(document = documents.last(), visibleStart = 0f), actual = bandAtTop)
        assertEquals(expected = 0f, actual = movedRowTop)
        assertEquals(
            expected = labelsNear(document = documents.last(), visibleStart = offset.toFloat()),
            actual = bandAfterScroll,
        )
    }

    @Test
    fun `given a thousand rows, when a document moves rows, then the near band follows the new boxes and a scroll`() {
        // Arrange
        val probe = RowsProbe()
        val documents = listOf(
            rowsStartingAt(lead = LEAD_DP),
            rowsStartingAt(lead = LEAD_DP, shiftAfterFirst = ROW_SIDE),
            rowsStartingAt(lead = 0f),
        )
        val shown = mutableStateOf(value = shownFrame(revision = FIRST_SHOWN_REVISION, document = documents.first()))
        val bandsAtTop = mutableListOf<List<String>>()
        var secondRowTop = 0f
        var bandAfterScroll = emptyList<String>()
        var offset = 0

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
            bandsAtTop += scene.placedLabels()
            documents.drop(n = 1).forEachIndexed { index, document ->
                shown.value = shownFrame(
                    revision = index + SECOND_SHOWN_REVISION,
                    document = document,
                    held = shown.value.applied,
                )
                scene.settle()
                bandsAtTop += scene.placedLabels()
            }
            secondRowTop = scene.row(index = 1).y
            scene.scrollBy(delta = SCROLL_STEP_PX)
            offset = scene.scrollPosition().offset
            bandAfterScroll = scene.placedLabels()
        }

        // Assert
        assertEquals(
            expected = documents.map { document -> labelsNear(document = document, visibleStart = 0f) },
            actual = bandsAtTop,
        )
        assertEquals(expected = documents.last().rowTops().getValue(key = 1), actual = secondRowTop)
        assertEquals(
            expected = labelsNear(document = documents.last(), visibleStart = offset.toFloat()),
            actual = bandAfterScroll,
        )
    }

    @Test
    fun `given rows placed near a window, when the window goes away, then a far row is placed`() {
        // Arrange
        val nodes = textNodes(count = THOUSAND_ROWS)
        val windowed = mutableStateOf(value = true)
        val bounds = mutableMapOf<Int, IntRect>()
        val farRow = textRowId(index = THOUSAND_ROWS - 1)
        var placedInWindow = true

        withDesktopScene { scene ->
            scene.setContent {
                val state = rememberScrollState()
                val window = remember {
                    val scroll = scrollOfTexts(nodes = nodes)
                    val index = ScrollIndex.of(scroll = scroll)
                    ScrollWindow(state = state, orientation = scroll.orientation, index = index)
                }
                PlacedNodes(
                    nodes = nodes,
                    width = VIEWPORT_SIDE,
                    height = THOUSAND_ROWS * TEXT_ROW_SIDE,
                    drawing = BoundsRecordingDrawing(bounds = bounds),
                    modifier = Modifier.verticalScroll(state = state),
                    window = window.takeIf { windowed.value },
                )
            }
            scene.settle()
            placedInWindow = farRow in bounds

            // Act
            windowed.value = false
            scene.settle()
        }

        // Assert
        assertFalse(actual = placedInWindow)
        assertTrue(actual = farRow in bounds)
    }
}

private fun scrollOfTexts(nodes: List<DocumentNode>) = scrollOf(
    children = nodes,
    orientation = DocumentNode.Scroll.Orientation.Vertical,
    content = nodes.size * TEXT_ROW_SIDE,
).root.children.single() as DocumentNode.Scroll

private fun rotatedRows() = scrollOf(
    children = rowsOf(count = THOUSAND_ROWS).mapIndexed { index, row ->
        row.copy(y = ((index + ROTATION_ROWS) % THOUSAND_ROWS) * ROW_SIDE)
    },
    orientation = DocumentNode.Scroll.Orientation.Vertical,
    content = THOUSAND_ROWS * ROW_SIDE,
)

private fun rowsStartingAt(lead: Float, shiftAfterFirst: Float = 0f) = scrollOf(
    children = rowsOf(count = THOUSAND_ROWS).mapIndexed { index, row ->
        row.copy(y = lead + row.y + if (index == 0) 0f else shiftAfterFirst)
    },
    orientation = DocumentNode.Scroll.Orientation.Vertical,
    content = lead + shiftAfterFirst + THOUSAND_ROWS * ROW_SIDE,
)

private fun ScreenDocument.rows(): List<DocumentNode> = (root.children.single() as DocumentNode.Scroll).children

private fun ScreenDocument.rowTops(): Map<Int, Float> = rows().mapIndexed { index, row -> index to row.y }.toMap()

private fun labelsNear(document: ScreenDocument, visibleStart: Float): List<String> =
    document.rows().mapIndexedNotNull { index, row ->
        val inBand = row.y + row.height > visibleStart - VIEWPORT_SIDE && row.y < visibleStart + 2 * VIEWPORT_SIDE
        rowLabel(index = index).takeIf { inBand }
    }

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
        width = TRIO_CONTAINER_WIDTH_DP,
        height = TRIO_CONTAINER_HEIGHT_DP,
        drawing = BoundsRecordingDrawing(bounds = bounds),
    )
}
