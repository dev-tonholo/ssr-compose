package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layoutId
import dev.tonholo.ssrcompose.consumer.testing.hasText
import dev.tonholo.ssrcompose.consumer.testing.textNode
import dev.tonholo.ssrcompose.consumer.testing.withDesktopScene
import dev.tonholo.ssrcompose.core.document.DocumentNode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val CHILD = 1
private const val CHANGED_TEXT = "changed"
private const val CHANGED_ROW = 3
private const val BOX_ROWS = 20
private const val MOVED_Y_DP = 30f
private const val ROW_TEXTS = 2
private const val FIRST_BOX_ID = 10_000
private const val FIRST_BOX_TEXT_ID = 20_000
private const val ROWS_HEIGHT = THOUSAND_ROWS * TEXT_ROW_SIDE

class ShortChildLoopTest {
    @Test
    fun `given a thousand children, when one is replaced by a new object, then only it is drawn again`() {
        // Arrange
        val drawing = CountingDrawing()
        val original = textNodes(count = THOUSAND_ROWS)
        val nodes = mutableStateOf(value = original, policy = referentialEqualityPolicy())

        withDesktopScene { scene ->
            scene.setContent {
                PlacedNodes(
                    nodes = nodes.value,
                    width = VIEWPORT_SIDE,
                    height = ROWS_HEIGHT,
                    drawing = drawing,
                    modifier = modifierThatNeverComparesEqual(),
                )
            }
            scene.settle()
            drawing.drawn.clear()

            // Act
            nodes.value = original.replacing(position = CHILD) { node -> node.withText() }
            scene.settle()

            // Assert
            assertTrue(actual = scene.hasText(text = CHANGED_TEXT))
            assertEquals(expected = listOf(textRowId(index = CHILD)), actual = drawing.drawn)
        }
    }

    @Test
    fun `given a thousand children, when one changes its text and moves, then the new text is at the new place`() {
        // Arrange
        val original = textNodes(count = THOUSAND_ROWS)
        val nodes = mutableStateOf(value = original, policy = referentialEqualityPolicy())
        var top = 0f

        withDesktopScene { scene ->
            scene.setContent {
                PlacedNodes(
                    nodes = nodes.value,
                    width = VIEWPORT_SIDE,
                    height = ROWS_HEIGHT,
                    drawing = CountingDrawing(),
                )
            }
            scene.settle()

            // Act
            nodes.value = original.replacing(position = CHILD) { node ->
                (node as DocumentNode.Text).copy(text = CHANGED_TEXT, y = MOVED_Y_DP)
            }
            scene.settle()
            top = scene.textNode(text = CHANGED_TEXT).boundsInRoot.top
        }

        // Assert
        assertEquals(expected = MOVED_Y_DP, actual = top)
    }

    @Test
    fun `given a thousand children, when an equal new list arrives, then none is drawn again`() {
        // Arrange
        val drawing = CountingDrawing()
        val original = textNodes(count = THOUSAND_ROWS)
        val nodes = mutableStateOf(value = original, policy = referentialEqualityPolicy())

        withDesktopScene { scene ->
            scene.setContent {
                PlacedNodes(
                    nodes = nodes.value,
                    width = VIEWPORT_SIDE,
                    height = ROWS_HEIGHT,
                    drawing = drawing,
                    modifier = modifierThatNeverComparesEqual(),
                )
            }
            scene.settle()
            drawing.drawn.clear()

            // Act
            nodes.value = original.toList()
            scene.settle()

            // Assert
            assertEquals(expected = emptyList(), actual = drawing.drawn)
        }
    }

    @Test
    fun `given rows that are boxes of two texts, when one text changes, then only its row and it are drawn again`() {
        // Arrange
        val drawing = CountingDrawing()
        val original = boxRows()
        val rows = mutableStateOf(value = original)

        withDesktopScene { scene ->
            scene.setContent {
                PlacedNodes(nodes = rows.value, width = VIEWPORT_SIDE, height = ROWS_HEIGHT, drawing = drawing)
            }
            scene.settle()
            drawing.drawn.clear()

            // Act
            rows.value = original.replacing(position = CHANGED_ROW) { row ->
                val box = row as DocumentNode.Box
                val texts = box.children.replacing(position = 0) { text -> text.withText() }
                box.copy(children = texts)
            }
            scene.settle()

            // Assert
            assertTrue(actual = scene.hasText(text = CHANGED_TEXT))
            val changedBox = FIRST_BOX_ID + CHANGED_ROW
            val changedText = FIRST_BOX_TEXT_ID + CHANGED_ROW * ROW_TEXTS
            assertEquals(expected = listOf(changedBox, changedText), actual = drawing.drawn)
        }
    }
}

private fun modifierThatNeverComparesEqual() = Modifier.layoutId(layoutId = Any())

private fun DocumentNode.withText() = (this as DocumentNode.Text).copy(text = CHANGED_TEXT)

private fun List<DocumentNode>.replacing(position: Int, change: (DocumentNode) -> DocumentNode): List<DocumentNode> =
    mapIndexed { index, node -> if (index == position) change(node) else node }

private fun boxRows(): List<DocumentNode> = List(size = BOX_ROWS) { row ->
    DocumentNode.Box(
        id = FIRST_BOX_ID + row,
        x = 0f,
        y = row * TEXT_ROW_SIDE * ROW_TEXTS,
        width = VIEWPORT_SIDE,
        height = TEXT_ROW_SIDE * ROW_TEXTS,
        children = List(size = ROW_TEXTS) { position ->
            val id = FIRST_BOX_TEXT_ID + row * ROW_TEXTS + position
            textNode(index = id - textRowId(index = 0), y = position * TEXT_ROW_SIDE)
        },
    )
}
