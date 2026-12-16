package dev.tonholo.ssrcompose.consumer.internal.document

import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

private const val DENSITY = 1f
private const val SCROLL_ID = 2
private const val FIRST_ROW_ID = 10
private const val ROW_COUNT = 5
private const val ROW_HEIGHT = 20f
private const val ROW_WIDTH = 100f
private const val VIEWPORT = 100f

class ScrollIndexTest {
    @Test
    fun `given a column of rows, when it is reconciled, then its scroll index is ordered`() {
        // Arrange
        val document = documentOf(scroll(children = rows()))

        // Act
        val index = reconcile(document = document).indexOfScroll()

        // Assert
        assertTrue(actual = index.ordered)
    }

    @Test
    fun `given rows placed out of order, when they are reconciled, then the scroll index is not ordered`() {
        // Arrange
        val shuffled = rows().let { rows -> listOf(rows[3], rows[0], rows[4], rows[1], rows[2]) }
        val document = documentOf(scroll(children = shuffled))

        // Act
        val index = reconcile(document = document).indexOfScroll()

        // Assert
        assertFalse(actual = index.ordered)
    }

    @Test
    fun `given a scroll with children, when it is reconciled, then the index holds each child's box along the axis`() {
        // Arrange
        val document = documentOf(scroll(children = rows()))

        // Act
        val index = reconcile(document = document).indexOfScroll()

        // Assert
        assertEquals(expected = ROW_COUNT, actual = index.size)
        assertEquals(expected = ROW_HEIGHT * 2, actual = index.startOf(child = 2))
        assertEquals(expected = ROW_HEIGHT * 3, actual = index.endOf(child = 2))
    }

    @Test
    fun `given a horizontal scroll, when it is reconciled, then the index follows x and width`() {
        // Arrange
        val columns = (0 until ROW_COUNT).map { position ->
            row(id = FIRST_ROW_ID + position, x = position * ROW_WIDTH, y = 0f)
        }
        val document = documentOf(scroll(children = columns, orientation = DocumentNode.Scroll.Orientation.Horizontal))

        // Act
        val index = reconcile(document = document).indexOfScroll()

        // Assert
        assertEquals(expected = ROW_WIDTH, actual = index.startOf(child = 1))
        assertEquals(expected = ROW_WIDTH * 2, actual = index.endOf(child = 1))
    }

    @Test
    fun `given a scroll that did not change, when the next document is reconciled, then it keeps the same index`() {
        // Arrange
        val first = reconcile(document = documentOf(scroll(children = rows())))

        // Act
        val second = reconcile(document = documentOf(scroll(children = rows())), held = first.applied)

        // Assert
        assertSame(expected = first.indexOfScroll(), actual = second.indexOfScroll())
    }

    @Test
    fun `given a scroll whose children changed, when the next document is reconciled, then it gets a new index`() {
        // Arrange
        val first = reconcile(document = documentOf(scroll(children = rows())))
        val moved = rows().mapIndexed { position, node ->
            if (position == 1) row(id = node.id, x = 0f, y = ROW_HEIGHT * ROW_COUNT) else node
        }

        // Act
        val second = reconcile(document = documentOf(scroll(children = moved)), held = first.applied)

        // Assert
        assertNotSame(illegal = first.indexOfScroll(), actual = second.indexOfScroll())
        assertEquals(expected = ROW_HEIGHT * ROW_COUNT, actual = second.indexOfScroll().startOf(child = 1))
    }

    @Test
    fun `given a scroll, when asked for the first child ending after a position, then an end on it is skipped`() {
        // Arrange
        val index = reconcile(document = documentOf(scroll(children = rows()))).indexOfScroll()

        // Act
        val first = index.firstEndingAfter(position = ROW_HEIGHT * 2)

        // Assert
        assertEquals(expected = 2, actual = first)
    }

    @Test
    fun `given the children of a scroll, when asked past the last end, then no child is found`() {
        // Arrange
        val index = reconcile(document = documentOf(scroll(children = rows()))).indexOfScroll()

        // Act
        val first = index.firstEndingAfter(position = ROW_HEIGHT * ROW_COUNT)

        // Assert
        assertEquals(expected = ROW_COUNT, actual = first)
    }

    @Test
    fun `given the children of a scroll, when asked before the first end, then the first child is found`() {
        // Arrange
        val index = reconcile(document = documentOf(scroll(children = rows()))).indexOfScroll()

        // Act
        val first = index.firstEndingAfter(position = -ROW_HEIGHT)

        // Assert
        assertEquals(expected = 0, actual = first)
    }
}

private fun reconcile(document: ScreenDocument, held: AppliedDocument? = null): ReconcileResult =
    DocumentReconciler.reconcile(held = held, received = document, density = DENSITY)

private fun ReconcileResult.indexOfScroll(): ScrollIndex =
    assertNotNull(actual = applied.scrollIndexes[SCROLL_ID])

private fun row(id: Int, x: Float, y: Float) = DocumentNode.Text(
    id = id,
    x = x,
    y = y,
    width = ROW_WIDTH,
    height = ROW_HEIGHT,
    text = "Row $id",
    style = plainStyle(),
)

private fun rows(): List<DocumentNode.Text> =
    (0 until ROW_COUNT).map { position -> row(id = FIRST_ROW_ID + position, x = 0f, y = position * ROW_HEIGHT) }

private fun scroll(
    children: List<DocumentNode>,
    orientation: DocumentNode.Scroll.Orientation = DocumentNode.Scroll.Orientation.Vertical,
) = DocumentNode.Scroll(
    id = SCROLL_ID,
    x = 0f,
    y = 0f,
    width = VIEWPORT,
    height = VIEWPORT,
    orientation = orientation,
    contentWidth = ROW_WIDTH * ROW_COUNT,
    contentHeight = ROW_HEIGHT * ROW_COUNT,
    children = children,
)
