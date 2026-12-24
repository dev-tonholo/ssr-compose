package dev.tonholo.ssrcompose.consumer.internal.document

import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.SlotContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val CARD = 2
private const val LATER = 3
private const val SWITCHER = 4
private const val INNER = 5
private const val COMPONENT = 6
private const val ROW_NODE = 7
private const val WIDTH = 100f
private const val HEIGHT = 20f
private const val TALL = 60f
private const val ROUNDED_SWITCHER = 8f
private const val ROUNDED_VARIANT = 10.666667f
private const val ROUNDED_NEXT = 18.666666f

private fun box(
    id: Int,
    y: Float = 0f,
    height: Float = HEIGHT,
    children: List<DocumentNode> = emptyList(),
) = DocumentNode.Box(id = id, x = 0f, y = y, width = WIDTH, height = height, children = children)

private fun switcher(
    vararg variants: List<DocumentNode>,
    id: Int = SWITCHER,
    y: Float = 0f,
) = DocumentNode.Switcher(
    id = id,
    x = 0f,
    y = y,
    width = WIDTH,
    height = HEIGHT,
    selected = 0,
    largestWidth = WIDTH,
    largestHeight = TALL * 2,
    variants = variants.toList(),
)

private fun tall(id: Int = SWITCHER, y: Float = 0f) =
    switcher(listOf(box(id = id * 10, height = TALL)), listOf(box(id = id * 10 + 1)), id = id, y = y)

private fun scrollBox(id: Int, vararg children: DocumentNode) = DocumentNode.Scroll(
    id = id,
    x = 0f,
    y = 0f,
    width = WIDTH,
    height = TALL * 2,
    orientation = DocumentNode.Scroll.Orientation.Vertical,
    contentWidth = WIDTH,
    contentHeight = TALL * 2,
    children = children.toList(),
)

private fun component(vararg nodes: DocumentNode) = componentNode(id = COMPONENT, name = "Card")
    .copy(slots = mapOf("content" to SlotContent(width = WIDTH, height = HEIGHT, nodes = nodes.toList())))

private fun reconciled(document: ScreenDocument) =
    DocumentReconciler.reconcile(held = null, received = document, density = 1f).applied

private fun raisedIn(document: ScreenDocument, chosen: Map<Int, Int> = emptyMap()): Set<Int> {
    val description = reconciled(document = document).switchers ?: return emptySet()
    return description.raisableIds.filterTo(destination = HashSet()) { id ->
        description.raises(id = id) { key -> chosen[key.id] ?: key.selected }
    }
}

class SwitcherDescriptionTest {
    @Test
    fun `given a document with no switcher, when reconciled, then it has no description`() {
        // Arrange
        val document = documentOf(box(id = CARD))

        // Act
        val result = reconciled(document = document).switchers

        // Assert
        assertNull(actual = result)
    }

    @Test
    fun `given switchers in a hidden variant and in a slot, when reconciled, then both ids are listed`() {
        // Arrange
        val outer = switcher(listOf(box(id = CARD)), listOf(tall(id = INNER)))
        val document = documentOf(outer, component(tall(id = ROW_NODE)))

        // Act
        val result = reconciled(document = document).switcherIds

        // Assert
        assertEquals(expected = setOf(SWITCHER, INNER, ROW_NODE), actual = result)
    }

    @Test
    fun `given a pending screen, when confirmed, then it keeps the description`() {
        // Arrange
        val asked = component().copy(measured = false)
        val result = DocumentReconciler.reconcile(
            held = null,
            received = documentOf(tall(), asked),
            density = 1f,
            pending = true,
        )

        // Act
        val confirmed = result.confirmed?.switcherIds

        // Assert
        assertEquals(expected = setOf(SWITCHER), actual = confirmed)
    }

    @Test
    fun `given a variant over a later row inside a scroll, when shown, then the switcher is raised`() {
        // Arrange
        val document = documentOf(scrollBox(id = CARD, tall(), box(id = ROW_NODE, y = HEIGHT)))

        // Act
        val result = raisedIn(document = document)

        // Assert
        assertEquals(expected = setOf(SWITCHER), actual = result)
    }

    @Test
    fun `given a variant taller than its scroll, when a node follows the scroll, then the scroll is not raised`() {
        // Arrange
        val list = scrollBox(id = CARD, tall(), box(id = ROW_NODE, y = HEIGHT))
        val button = box(id = LATER, y = HEIGHT)
        val document = documentOf(list.copy(height = HEIGHT, contentHeight = TALL * 2), button)

        // Act
        val result = raisedIn(document = document)

        // Assert
        assertEquals(expected = setOf(SWITCHER), actual = result)
    }

    @Test
    fun `given a later node the variant only touches, when rounding differs, then nothing is raised`() {
        // Arrange
        val switcher = switcher(
            listOf(box(id = 40, height = ROUNDED_VARIANT)),
            listOf(box(id = 41)),
            y = ROUNDED_SWITCHER,
        ).copy(height = ROUNDED_SWITCHER)
        val card = box(id = CARD, height = ROUNDED_SWITCHER * 2, children = listOf(switcher))
        val document = documentOf(card, box(id = LATER, y = ROUNDED_NEXT))

        // Act
        val result = raisedIn(document = document)

        // Assert
        assertEquals(expected = emptySet(), actual = result)
    }

    @Test
    fun `given a variant that goes up over an earlier place, when a later node is there, then it is raised`() {
        // Arrange
        val switcher = switcher(listOf(box(id = 40, y = -TALL)), listOf(box(id = 41)))
        val card = box(id = CARD, y = TALL, children = listOf(switcher))
        val document = documentOf(card, box(id = LATER))

        // Act
        val result = raisedIn(document = document)

        // Assert
        assertEquals(expected = setOf(CARD), actual = result)
    }

    @Test
    fun `given a switcher in a variant that is not shown, when asked, then it raises nothing`() {
        // Arrange
        val inner = box(id = CARD, children = listOf(tall(id = INNER)))
        val outer = switcher(listOf(box(id = ROW_NODE)), listOf(inner, box(id = LATER, y = HEIGHT)))
        val document = documentOf(outer)

        // Act
        val hidden = raisedIn(document = document)
        val shown = raisedIn(document = document, chosen = mapOf(SWITCHER to 1))

        // Assert
        assertEquals(expected = emptySet<Int>() to setOf(CARD), actual = hidden to shown)
    }

    @Test
    fun `given a switcher before another node of a slot, when its variant covers it, then only it is raised`() {
        // Arrange
        val document = documentOf(component(tall(), box(id = ROW_NODE, y = HEIGHT)))

        // Act
        val result = raisedIn(document = document)

        // Assert
        assertEquals(expected = setOf(SWITCHER), actual = result)
    }
}
