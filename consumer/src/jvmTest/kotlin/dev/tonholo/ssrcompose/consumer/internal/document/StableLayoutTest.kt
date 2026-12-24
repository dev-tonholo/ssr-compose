package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.IntRect
import dev.tonholo.ssrcompose.consumer.testing.ROOT_SIDE_DP
import dev.tonholo.ssrcompose.consumer.testing.hasText
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.consumer.testing.shownFrame
import dev.tonholo.ssrcompose.consumer.testing.withDesktopScene
import dev.tonholo.ssrcompose.core.document.DocumentNode
import java.lang.ref.WeakReference
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val VISIBLE_ROW = 3
private const val ROWS = 3
private const val REVISIONS = 5
private const val CHANGED_TEXT = "changed"
private const val MOVE_DP = 10f
private const val ONE_PLACEMENT = 1
private const val COLLECTION_TIMEOUT_NANOS = 5_000_000_000L
private const val COLLECTION_POLL_MILLIS = 50L

class StableLayoutTest {
    @Test
    fun `given a thousand rows in a scroll in a box, when a visible text changes, then neither is laid out again`() {
        // Arrange
        val boxCounts = LayoutCounts()
        val scrollCounts = LayoutCounts()
        val scroll = mutableStateOf(value = textScroll())
        var before = IntArray(size = 0)
        var after = IntArray(size = 0)

        withDesktopScene { scene ->
            scene.setContent { BoxOfScroll(scroll = scroll.value, boxCounts = boxCounts, scrollCounts = scrollCounts) }
            scene.settle()
            before = scene.pixels()
            boxCounts.reset()
            scrollCounts.reset()

            // Act
            scroll.value = textScroll(changed = mapOf(VISIBLE_ROW to CHANGED_TEXT))
            scene.settle()
            after = scene.pixels()

            // Assert
            assertTrue(actual = scene.hasText(text = CHANGED_TEXT))
            assertNotEquals(
                illegal = rowPixels(pixels = before, row = VISIBLE_ROW),
                actual = rowPixels(pixels = after, row = VISIBLE_ROW),
            )
            assertEquals(
                expected = rowPixels(pixels = before, row = VISIBLE_ROW + 1),
                actual = rowPixels(pixels = after, row = VISIBLE_ROW + 1),
            )
            assertEquals(expected = 0, actual = scrollCounts.measured)
            assertEquals(expected = 0, actual = scrollCounts.placed)
            assertEquals(expected = 0, actual = boxCounts.measured)
            assertEquals(expected = 0, actual = boxCounts.placed)
        }
    }

    @Test
    fun `given a box of three texts, when new texts of the same sizes arrive, then the old nodes are released`() {
        // Arrange
        var current = labelledTrio(label = "first")
        val revision = mutableIntStateOf(value = 0)
        val released = WeakReference(current.first())
        var collected = false

        withDesktopScene { scene ->
            scene.setContent {
                revision.intValue
                PlacedNodes(
                    nodes = current,
                    width = TRIO_CONTAINER_WIDTH_DP,
                    height = TRIO_CONTAINER_HEIGHT_DP,
                    drawing = object : NodeDrawing {
                        @Composable
                        override fun Draw(node: DocumentNode) {
                            NodeBox {}
                        }
                    },
                )
            }
            scene.settle()

            // Act
            repeat(times = 2) { update ->
                current = labelledTrio(label = "update-$update")
                revision.intValue += 1
                scene.settle()
            }
            collected = isCollected(reference = released)
        }

        // Assert
        assertTrue(actual = collected)
    }

    @Test
    fun `given many revisions of a list, when only the last is held, then the first nodes are released`() {
        // Arrange
        var held = DocumentReconciler.reconcile(held = null, received = textRowsDocument(rows = ROWS), density = 1f)
        val released = WeakReference(held.applied.nodesById[textRowId(index = 0)])

        // Act
        repeat(times = REVISIONS) { update ->
            held = DocumentReconciler.reconcile(
                held = held.applied,
                received = textRowsDocument(rows = ROWS, changed = mapOf(0 to "update-$update")),
                density = 1f,
            )
        }
        val collected = isCollected(reference = released)

        // Assert
        assertTrue(actual = collected)
        assertNotNull(actual = held.applied.nodesById[textRowId(index = 0)])
    }

    @Test
    fun `given a box of three children, when the middle one moves, then it is placed there and nothing is measured`() {
        // Arrange
        val counts = LayoutCounts()
        val bounds = mutableMapOf<Int, IntRect>()
        val nodes = mutableStateOf(value = trio())
        val moved = trio(middleX = TRIO_MIDDLE_X_DP + MOVE_DP)

        withDesktopScene { scene ->
            scene.setContent {
                PlacedNodes(
                    nodes = nodes.value,
                    width = TRIO_CONTAINER_WIDTH_DP,
                    height = TRIO_CONTAINER_HEIGHT_DP,
                    modifier = remember { Modifier.counted(counts = counts) },
                    drawing = BoundsRecordingDrawing(bounds = bounds),
                )
            }
            scene.render().close()
            counts.reset()

            // Act
            nodes.value = moved
            scene.render().close()
        }

        // Assert
        assertEquals(expected = (TRIO_MIDDLE_X_DP + MOVE_DP).toInt(), actual = bounds[TRIO_MIDDLE_ID]?.left)
        assertEquals(expected = ONE_PLACEMENT, actual = counts.placed)
        assertEquals(expected = 0, actual = counts.measured)
    }

    @Test
    fun `given a thousand rows, when a revision only confirms a component, then no layout is measured`() {
        // Arrange
        val counts = LayoutCounts()
        val indexes = ScrollIndexes()
        val unconfirmed = rowsOf(count = THOUSAND_ROWS).map { row -> row.copy(measured = false) }
        val shown = mutableStateOf(
            value = shownFrame(
                revision = FIRST_SHOWN_REVISION,
                document = scrollOf(
                    children = unconfirmed,
                    orientation = DocumentNode.Scroll.Orientation.Vertical,
                    content = THOUSAND_ROWS * ROW_SIDE,
                ),
            ),
        )

        withDesktopScene { scene ->
            scene.setContent {
                indexes.update(indexes = shown.value.applied.scrollIndexes)
                DrawnDocument(
                    document = shown.value.document,
                    fonts = { FontFamily.SansSerif },
                    scrollIndexes = indexes,
                    modifier = remember { Modifier.counted(counts = counts) },
                    component = { Box(modifier = Modifier.fillMaxSize()) },
                )
            }
            scene.settle()
            counts.reset()

            // Act
            shown.value = shownFrame(
                revision = SECOND_SHOWN_REVISION,
                document = scrollOfRows(count = THOUSAND_ROWS),
                held = shown.value.applied,
            )
            scene.settle()
        }

        // Assert
        assertEquals(expected = 0, actual = counts.measured)
    }
}

private fun labelledTrio(label: String): List<DocumentNode> = trio().map { box ->
    DocumentNode.Text(
        id = box.id,
        x = box.x,
        y = box.y,
        width = box.width,
        height = box.height,
        text = label,
        style = plainStyle(),
    )
}

private fun textScroll(changed: Map<Int, String> = emptyMap()): DocumentNode.Scroll =
    textRowsDocument(rows = THOUSAND_ROWS, changed = changed).root.children.single() as DocumentNode.Scroll

private fun rowPixels(pixels: IntArray, row: Int): List<Int> {
    val width = ROOT_SIDE_DP.toInt()
    val first = (row * TEXT_ROW_SIDE).toInt() * width
    return pixels.slice(indices = first until first + TEXT_ROW_SIDE.toInt() * width)
}

@Composable
private fun BoxOfScroll(scroll: DocumentNode.Scroll, boxCounts: LayoutCounts, scrollCounts: LayoutCounts) {
    PlacedNodes(
        nodes = listOf(scroll),
        width = scroll.width,
        height = scroll.height,
        modifier = remember { Modifier.counted(counts = boxCounts) },
        drawing = object : NodeDrawing {
            @Composable
            override fun Draw(node: DocumentNode) {
                ScrollOfTexts(scroll = node as DocumentNode.Scroll, counts = scrollCounts)
            }
        },
    )
}

@Composable
private fun ScrollOfTexts(scroll: DocumentNode.Scroll, counts: LayoutCounts) {
    val state = rememberScrollState()
    PlacedNodes(
        nodes = scroll.children,
        width = scroll.contentWidth,
        height = scroll.contentHeight,
        modifier = remember { Modifier.counted(counts = counts) }.verticalScroll(state = state),
        window = ScrollWindow(state = state, orientation = scroll.orientation, index = ScrollIndex.of(scroll = scroll)),
        drawing = object : NodeDrawing {
            @Composable
            override fun Draw(node: DocumentNode) {
                DrawnNode(node = node, fonts = { FontFamily.SansSerif }, component = {})
            }
        },
    )
}

@Suppress("ExplicitGarbageCollectionCall")
private fun isCollected(reference: WeakReference<*>): Boolean {
    val deadline = System.nanoTime() + COLLECTION_TIMEOUT_NANOS
    while (reference.get() != null && System.nanoTime() < deadline) {
        System.gc()
        Thread.sleep(COLLECTION_POLL_MILLIS)
    }
    return reference.get() == null
}
