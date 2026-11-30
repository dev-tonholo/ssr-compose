package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.ui.unit.Density
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.SlotContent
import kotlin.test.Test
import kotlin.test.assertEquals

private const val DENSITY = 3f
private const val TOO_LONG_DP = 100_000f
private const val ORDINARY_DP = 1_000f
private const val PAST_INT_DP = 1e9f
private const val TOO_LARGE_TOGETHER_DP = 20_000f
private const val NARROW_DP = 10f
private const val NODE_ID = 2
private const val CHILD_ID = 3

// 16,777,215 px, the largest side of a layout, divided by DENSITY, and the next whole dp.
private const val LAYOUT_LIMIT_DP = 5_592_405f
private const val OVER_LAYOUT_LIMIT_DP = 5_592_406f

private fun box(id: Int, width: Float, height: Float) =
    DocumentNode.Box(id = id, x = 0f, y = 0f, width = width, height = height)

private fun scroll(contentWidth: Float, contentHeight: Float) = DocumentNode.Scroll(
    id = NODE_ID,
    x = 0f,
    y = 0f,
    width = NARROW_DP,
    height = NARROW_DP,
    orientation = DocumentNode.Scroll.Orientation.Vertical,
    contentWidth = contentWidth,
    contentHeight = contentHeight,
)

private fun measurable(vararg nodes: DocumentNode): List<Boolean> =
    nodes.map { node -> documentOf(node).isMeasurableAt(density = Density(density = DENSITY)) }

class MeasurableDocumentTest {
    @Test
    fun `given a node of 1,000 dp a side, when checked at density 3, then Compose can measure it`() {
        // Arrange
        val node = box(id = NODE_ID, width = ORDINARY_DP, height = ORDINARY_DP)

        // Act
        val actual = measurable(node)

        // Assert
        assertEquals(expected = listOf(true), actual = actual)
    }

    @Test
    fun `given a node with one side too long, when checked, then Compose cannot measure it`() {
        // Arrange
        val tall = box(id = NODE_ID, width = NARROW_DP, height = TOO_LONG_DP)
        val wide = box(id = NODE_ID, width = TOO_LONG_DP, height = NARROW_DP)

        // Act
        val actual = measurable(tall, wide)

        // Assert
        assertEquals(expected = listOf(false, false), actual = actual)
    }

    @Test
    fun `given a side too long for an Int of px, when checked, then Compose cannot measure it`() {
        // Arrange
        val nodes = listOf(PAST_INT_DP, Float.MAX_VALUE).flatMap { side ->
            listOf(
                box(id = NODE_ID, width = NARROW_DP, height = side),
                box(id = NODE_ID, width = side, height = NARROW_DP),
                scroll(contentWidth = NARROW_DP, contentHeight = side),
                scroll(contentWidth = side, contentHeight = NARROW_DP),
            )
        }

        // Act
        val actual = measurable(*nodes.toTypedArray())

        // Assert
        assertEquals(expected = nodes.map { false }, actual = actual)
    }

    @Test
    fun `given two sides that fit alone but not together, when checked, then Compose cannot measure it`() {
        // Arrange
        val node = box(id = NODE_ID, width = TOO_LARGE_TOGETHER_DP, height = TOO_LARGE_TOGETHER_DP)

        // Act
        val actual = measurable(node)

        // Assert
        assertEquals(expected = listOf(false), actual = actual)
    }

    @Test
    fun `given scroll content of 100,000 dp on either side, when checked at density 3, then it can be measured`() {
        // Arrange
        val tall = scroll(contentWidth = NARROW_DP, contentHeight = TOO_LONG_DP)
        val wide = scroll(contentWidth = TOO_LONG_DP, contentHeight = NARROW_DP)

        // Act
        val actual = measurable(tall, wide)

        // Assert
        assertEquals(expected = listOf(true, true), actual = actual)
    }

    @Test
    fun `given scroll content at the layout limit on both sides, when checked, then it can be measured`() {
        // Arrange
        val content = scroll(contentWidth = LAYOUT_LIMIT_DP, contentHeight = LAYOUT_LIMIT_DP)

        // Act
        val actual = measurable(content)

        // Assert
        assertEquals(expected = listOf(true), actual = actual)
    }

    @Test
    fun `given a scroll viewport too long on one side, when checked, then Compose cannot measure it`() {
        // Arrange
        val tall = scroll(contentWidth = NARROW_DP, contentHeight = TOO_LONG_DP).copy(height = TOO_LONG_DP)
        val wide = scroll(contentWidth = TOO_LONG_DP, contentHeight = NARROW_DP).copy(width = TOO_LONG_DP)

        // Act
        val actual = measurable(tall, wide)

        // Assert
        assertEquals(expected = listOf(false, false), actual = actual)
    }

    @Test
    fun `given scroll content over the layout limit on either side, when checked, then it cannot be measured`() {
        // Arrange
        val tall = scroll(contentWidth = NARROW_DP, contentHeight = OVER_LAYOUT_LIMIT_DP)
        val wide = scroll(contentWidth = OVER_LAYOUT_LIMIT_DP, contentHeight = NARROW_DP)

        // Act
        val actual = measurable(tall, wide)

        // Assert
        assertEquals(expected = listOf(false, false), actual = actual)
    }

    @Test
    fun `given a node too tall at any depth, drawn or not, when checked, then Compose cannot measure it`() {
        // Arrange
        val tall = box(id = CHILD_ID, width = NARROW_DP, height = TOO_LONG_DP)
        val inBox = box(id = NODE_ID, width = NARROW_DP, height = NARROW_DP).copy(children = listOf(tall))
        val inScroll = scroll(contentWidth = NARROW_DP, contentHeight = NARROW_DP).copy(children = listOf(tall))
        val inHiddenVariant = DocumentNode.Switcher(
            id = NODE_ID,
            x = 0f,
            y = 0f,
            width = NARROW_DP,
            height = NARROW_DP,
            selected = 0,
            largestWidth = NARROW_DP,
            largestHeight = TOO_LONG_DP,
            variants = listOf(emptyList(), listOf(tall)),
        )
        val inSlot = componentNode(id = NODE_ID, name = "Section").copy(
            slots = mapOf("content" to SlotContent(width = NARROW_DP, height = NARROW_DP, nodes = listOf(tall))),
        )

        // Act
        val actual = measurable(inBox, inScroll, inHiddenVariant, inSlot)

        // Assert
        assertEquals(expected = listOf(false, false, false, false), actual = actual)
    }

    @Test
    fun `given a component max too large for Constraints, when checked, then Compose cannot measure it`() {
        // Arrange
        val nodes = listOf(
            componentNode(id = NODE_ID, name = "Section").copy(maxWidth = TOO_LONG_DP, maxHeight = null),
            componentNode(id = NODE_ID, name = "Section").copy(maxWidth = NARROW_DP, maxHeight = TOO_LONG_DP),
            componentNode(id = NODE_ID, name = "Section").copy(maxWidth = PAST_INT_DP, maxHeight = null),
            componentNode(id = NODE_ID, name = "Section").copy(maxWidth = NARROW_DP, maxHeight = PAST_INT_DP),
            componentNode(id = NODE_ID, name = "Section").copy(
                maxWidth = TOO_LARGE_TOGETHER_DP,
                maxHeight = TOO_LARGE_TOGETHER_DP,
            ),
        )

        // Act
        val actual = measurable(*nodes.toTypedArray())

        // Assert
        assertEquals(expected = nodes.map { false }, actual = actual)
    }

    @Test
    fun `given a component min too large with null max, when checked, then Compose cannot measure it`() {
        // Arrange
        val nodes = listOf(
            componentNode(id = NODE_ID, name = "Section").copy(minWidth = TOO_LONG_DP, maxWidth = null),
            componentNode(id = NODE_ID, name = "Section").copy(minHeight = TOO_LONG_DP, maxHeight = null),
            componentNode(id = NODE_ID, name = "Section").copy(minWidth = PAST_INT_DP, maxWidth = null),
            componentNode(id = NODE_ID, name = "Section").copy(minHeight = PAST_INT_DP, maxHeight = null),
        )

        // Act
        val actual = measurable(*nodes.toTypedArray())

        // Assert
        assertEquals(expected = nodes.map { false }, actual = actual)
    }

    @Test
    fun `given a component slot content too large, when checked, then Compose cannot measure it`() {
        // Arrange
        val wideSlot = SlotContent(width = TOO_LONG_DP, height = NARROW_DP, nodes = emptyList())
        val tallSlot = SlotContent(width = NARROW_DP, height = TOO_LONG_DP, nodes = emptyList())
        val nodes = listOf(
            componentNode(id = NODE_ID, name = "Section").copy(slots = mapOf("content" to wideSlot)),
            componentNode(id = NODE_ID, name = "Section").copy(slots = mapOf("content" to tallSlot)),
        )

        // Act
        val actual = measurable(*nodes.toTypedArray())

        // Assert
        assertEquals(expected = nodes.map { false }, actual = actual)
    }
}
