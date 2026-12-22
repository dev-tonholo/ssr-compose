package dev.tonholo.ssrcompose.consumer.internal.document

import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertSame

private const val DENSITY = 1f
private const val SCROLL_ID = 2
private const val FIRST_ROW_ID = 10
private const val ROW_COUNT = 5
private const val ROW_HEIGHT = 20f
private const val ROW_WIDTH = 100f
private const val VIEWPORT = 100f
private const val FAR = 2_000f
private const val BOX_COUNT = 200
private const val STRETCH_COUNT = 100
private const val SEED = 343

class ScrollIndexTest {
    @Test
    fun `given a column, when asked for a stretch of it, then the children that reach into it are found`() {
        // Arrange
        val index = indexOf(children = rows())

        // Act
        val found = index.childrenBetween(start = ROW_HEIGHT * 1.5f, end = ROW_HEIGHT * 3.5f)

        // Assert
        assertEquals(expected = listOf(1, 2, 3), actual = found.asList())
    }

    @Test
    fun `given a column, when a child ends where the stretch starts or starts where it ends, then it is left out`() {
        // Arrange
        val index = indexOf(children = rows())

        // Act
        val found = index.childrenBetween(start = ROW_HEIGHT * 2, end = ROW_HEIGHT * 3)

        // Assert
        assertEquals(expected = listOf(2), actual = found.asList())
    }

    @Test
    fun `given a column, when asked for a stretch before or after it, then no child is found`() {
        // Arrange
        val index = indexOf(children = rows())

        // Act
        val before = index.childrenBetween(start = -ROW_HEIGHT, end = 0f)
        val after = index.childrenBetween(start = ROW_HEIGHT * ROW_COUNT, end = ROW_HEIGHT * ROW_COUNT * 2)

        // Assert
        assertEquals(expected = emptyList(), actual = before.asList())
        assertEquals(expected = emptyList(), actual = after.asList())
    }

    @Test
    fun `given a scroll with no children, when asked for any stretch, then no child is found`() {
        // Arrange
        val index = indexOf(children = emptyList())

        // Act
        val found = index.childrenBetween(start = 0f, end = VIEWPORT)

        // Assert
        assertEquals(expected = emptyList(), actual = found.asList())
    }

    @Test
    fun `given a horizontal scroll, when asked for a stretch, then it follows x and width`() {
        // Arrange
        val columns = (0 until ROW_COUNT).map { position ->
            row(id = FIRST_ROW_ID + position, x = position * ROW_WIDTH, y = 0f)
        }
        val index = indexOf(children = columns, orientation = DocumentNode.Scroll.Orientation.Horizontal)

        // Act
        val found = index.childrenBetween(start = ROW_WIDTH, end = ROW_WIDTH * 2.5f)

        // Assert
        assertEquals(expected = listOf(1, 2), actual = found.asList())
    }

    @Test
    fun `given rows placed out of order, when asked for a stretch, then they are found in document order`() {
        // Arrange
        val index = indexOf(children = shuffledRows())

        // Act
        val found = index.childrenBetween(start = ROW_HEIGHT * 2, end = ROW_HEIGHT * ROW_COUNT)

        // Assert
        assertEquals(expected = listOf(0, 2, 4), actual = found.asList())
    }

    @Test
    fun `given only the first and the last child near the top, when asked for the top, then just the two are found`() {
        // Arrange
        val far = rows().map { row -> row.copy(id = row.id + ROW_COUNT, y = row.y + FAR) }
        val index = indexOf(children = listOf(rows().first()) + far + rows()[1])

        // Act
        val found = index.childrenBetween(start = 0f, end = VIEWPORT)

        // Assert
        assertEquals(expected = listOf(0, ROW_COUNT + 1), actual = found.asList())
    }

    @Test
    fun `given a child as tall as the content, when asked for a far stretch, then it is found with the rows there`() {
        // Arrange
        val background = row(id = FIRST_ROW_ID + ROW_COUNT, x = 0f, y = 0f).copy(height = ROW_HEIGHT * ROW_COUNT)
        val index = indexOf(children = listOf(background) + rows())

        // Act
        val found = index.childrenBetween(start = ROW_HEIGHT * 3, end = ROW_HEIGHT * 4)

        // Assert
        assertEquals(expected = listOf(0, 4), actual = found.asList())
    }

    @Test
    fun `given many children in one stretch, when asked for it, then every one is found`() {
        // Arrange
        val index = indexOf(children = List(size = BOX_COUNT) { row(id = FIRST_ROW_ID + it, x = 0f, y = it.toFloat()) })

        // Act
        val found = index.childrenBetween(start = 0f, end = FAR)

        // Assert
        assertEquals(expected = (0 until BOX_COUNT).toList(), actual = found.asList())
    }

    @Test
    fun `given boxes at random places, when asked for any stretch, then it finds the same as looking at each one`() {
        // Arrange
        val random = Random(seed = SEED)
        val boxes = List(size = BOX_COUNT) { position ->
            row(id = FIRST_ROW_ID + position, x = 0f, y = random.upTo(end = FAR))
                .copy(height = random.upTo(end = VIEWPORT))
        }
        val index = indexOf(children = boxes)
        val stretches = List(size = STRETCH_COUNT) {
            val start = random.upTo(end = FAR)
            start to start + random.upTo(end = VIEWPORT)
        }

        // Act
        val found = stretches.map { [start, end] -> index.childrenBetween(start = start, end = end).asList() }

        // Assert
        val expected = stretches.map { [start, end] ->
            boxes.indices.filter { child -> boxes[child].y + boxes[child].height > start && boxes[child].y < end }
        }
        assertEquals(expected = expected, actual = found)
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
    fun `given a scroll where only a text changed, when the next document is reconciled, then it keeps the index`() {
        // Arrange
        val first = reconcile(document = documentOf(scroll(children = shuffledRows())))
        val changed = shuffledRows().mapIndexed { position, row -> if (position == 1) row.copy(text = "New") else row }

        // Act
        val second = reconcile(document = documentOf(scroll(children = changed)), held = first.applied)

        // Assert
        assertSame(expected = first.indexOfScroll(), actual = second.indexOfScroll())
    }

    @Test
    fun `given a scroll where the box of a child changed, when reconciled, then the index is as good as a new one`() {
        // Arrange
        val rows = rows()
        val first = reconcile(document = documentOf(scroll(children = rows)))
        val last = rows.last()
        val others = rows - last
        val changed = listOf(
            rows + row(id = last.id + 1, x = 0f, y = ROW_HEIGHT * ROW_COUNT),
            others,
            others + last.copy(height = ROW_HEIGHT * 2),
            others + last.copy(y = last.y + ROW_HEIGHT / 2, height = ROW_HEIGHT / 2),
            others.dropLast(n = 1) + last + others.last(),
        ).map { children -> documentOf(scroll(children = children)) }

        // Act
        val found = changed.map { document ->
            reconcile(document = document, held = first.applied).indexOfScroll().childrenInEachHalfRow()
        }

        // Assert
        val expected = changed.map { document ->
            reconcile(document = document).indexOfScroll().childrenInEachHalfRow()
        }
        assertEquals(expected = expected, actual = found)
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
        val found = second.indexOfScroll().childrenBetween(start = ROW_HEIGHT * ROW_COUNT, end = FAR)
        assertNotSame(illegal = first.indexOfScroll(), actual = second.indexOfScroll())
        assertEquals(expected = listOf(1), actual = found.asList())
    }
}

private fun Random.upTo(end: Float): Float = nextFloat() * end

private fun ScrollIndex.childrenInEachHalfRow(): List<List<Int>> = List(size = (ROW_COUNT + 1) * 2) { half ->
    childrenBetween(start = half * ROW_HEIGHT / 2, end = (half + 1) * ROW_HEIGHT / 2).asList()
}

private fun indexOf(
    children: List<DocumentNode>,
    orientation: DocumentNode.Scroll.Orientation = DocumentNode.Scroll.Orientation.Vertical,
): ScrollIndex =
    reconcile(document = documentOf(scroll(children = children, orientation = orientation))).indexOfScroll()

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

private fun shuffledRows() = rows().let { rows -> listOf(rows[3], rows[0], rows[4], rows[1], rows[2]) }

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
