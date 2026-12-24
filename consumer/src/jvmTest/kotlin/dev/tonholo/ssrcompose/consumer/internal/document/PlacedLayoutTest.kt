package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.runtime.snapshots.Snapshot
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

private const val ROWS = 3
private const val CHANGED_ROW = 0
private const val CHANGED_TEXT = "changed"
private const val HEIGHT = ROWS * TEXT_ROW_SIDE
private const val MIDDLE_ROW = THOUSAND_ROWS / 2
private const val THOUSAND_ROWS_HEIGHT = THOUSAND_ROWS * TEXT_ROW_SIDE
private const val SECOND_CHANGED_ROW = 1
private const val SEED = 343
private const val STEPS = 200
private const val RANDOM_ROWS = 20
private const val RANDOM_HEIGHT = RANDOM_ROWS * TEXT_ROW_SIDE

class PlacedLayoutTest {
    @Test
    fun `given a thousand children, when one changed, then only the changed one is read`() {
        // Arrange
        val rows = textNodes(count = THOUSAND_ROWS)
        val held = ReconciledNodes(nodes = rows, previous = rows, changed = IntArray(size = 0))
        val changed = textNodes(count = THOUSAND_ROWS, changed = mapOf(MIDDLE_ROW to CHANGED_TEXT))[MIDDLE_ROW]
        val inner = ReadRecordingList(nodes = rows.toMutableList().also { it[MIDDLE_ROW] = changed })
        val next = ReconciledNodes(nodes = inner, previous = held, changed = intArrayOf(MIDDLE_ROW))
        val layout = layoutOf(nodes = held, height = THOUSAND_ROWS_HEIGHT)

        // Act
        layout.update(nodes = next, width = VIEWPORT_SIDE, height = THOUSAND_ROWS_HEIGHT, window = null)

        // Assert
        assertEquals(expected = setOf(MIDDLE_ROW), actual = inner.read)
        assertSame(expected = changed, actual = layout.slots[MIDDLE_ROW].node)
    }

    @Test
    fun `given a revision the layout never got, when the next one arrives, then both changes are drawn`() {
        // Arrange
        val first = reconciled(held = null, received = textRowsDocument(rows = ROWS))
        val missed = reconciled(
            held = first,
            received = textRowsDocument(rows = ROWS, changed = mapOf(CHANGED_ROW to CHANGED_TEXT)),
        )
        val latest = reconciled(
            held = missed,
            received = textRowsDocument(
                rows = ROWS,
                changed = mapOf(CHANGED_ROW to CHANGED_TEXT, SECOND_CHANGED_ROW to CHANGED_TEXT),
            ),
        )
        val layout = layoutOf(nodes = first.rows(), height = HEIGHT)

        // Act
        layout.update(nodes = latest.rows(), width = VIEWPORT_SIDE, height = HEIGHT, window = null)

        // Assert
        assertSame(expected = latest.rows()[CHANGED_ROW], actual = layout.slots[CHANGED_ROW].node)
        assertSame(expected = latest.rows()[SECOND_CHANGED_ROW], actual = layout.slots[SECOND_CHANGED_ROW].node)
    }

    @Test
    fun `given random revisions of which some are missed, when each arrives, then every slot holds its node`() {
        // Arrange
        val revisions = RandomRevisions(random = Random(seed = SEED), rows = RANDOM_ROWS)
        var held = reconciled(held = null, received = revisions.next())
        val layout = layoutOf(nodes = held.rows(), height = RANDOM_HEIGHT)

        repeat(times = STEPS) { step ->
            held = reconciled(held = held, received = revisions.next())
            if (revisions.isMissed()) return@repeat

            // Act
            layout.update(nodes = held.rows(), width = VIEWPORT_SIDE, height = RANDOM_HEIGHT, window = null)

            // Assert
            val message = "seed $SEED, step $step"
            assertEquals(expected = held.rows().size, actual = layout.slots.size, message = message)
            held.rows().forEachIndexed { position, node ->
                assertSame(expected = node, actual = layout.slots[position].node, message = message)
            }
        }
    }

    @Test
    fun `given an update that was abandoned, when the same children arrive again, then the changed child is drawn`() {
        // Arrange
        val original = textNodes(count = ROWS)
        val changed = textNodes(count = ROWS, changed = mapOf(CHANGED_ROW to CHANGED_TEXT))
        val layout = PlacedLayout(
            initial = PlacedGeometry.of(nodes = original, width = VIEWPORT_SIDE, height = HEIGHT, window = null),
            nodes = original,
        )
        val abandoned = Snapshot.takeMutableSnapshot()
        abandoned.enter { layout.update(nodes = changed, width = VIEWPORT_SIDE, height = HEIGHT, window = null) }
        abandoned.dispose()

        // Act
        layout.update(nodes = changed, width = VIEWPORT_SIDE, height = HEIGHT, window = null)

        // Assert
        assertSame(expected = changed[CHANGED_ROW], actual = layout.slots[CHANGED_ROW].node)
    }
}

private fun reconciled(held: AppliedDocument?, received: ScreenDocument): AppliedDocument =
    DocumentReconciler.reconcile(held = held, received = received, density = 1f).applied

private fun AppliedDocument.rows(): List<DocumentNode> =
    (document.root.children.single() as DocumentNode.Scroll).children

private fun layoutOf(nodes: List<DocumentNode>, height: Float) = PlacedLayout(
    initial = PlacedGeometry.of(nodes = nodes, width = VIEWPORT_SIDE, height = height, window = null),
    nodes = nodes,
)

private class ReadRecordingList(private val nodes: List<DocumentNode>) : AbstractList<DocumentNode>() {
    val read = mutableSetOf<Int>()

    override val size: Int get() = nodes.size

    override fun get(index: Int): DocumentNode {
        read.add(element = index)
        return nodes[index]
    }
}
