package dev.tonholo.ssrcompose.core.document

import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.message.ActionId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

private const val ROOT_ID = 1
private const val VIEWPORT_SIZE = 400f
private const val ITEM_SIZE = 100f
private const val TEXT_SIZE = 14f
private const val REGULAR_WEIGHT = 400
private const val ROW_COUNT = 1_000
private const val DEEP_CHAIN_DEPTH = 128
private const val COMPONENT_HEIGHT = 40f
private val BLACK = DocumentColor(argb = 0xFF000000u)

private fun textNode(id: Int, text: String = "Item $id"): DocumentNode.Text = DocumentNode.Text(
    id = id,
    x = 0f,
    y = 0f,
    width = ITEM_SIZE,
    height = ITEM_SIZE,
    text = text,
    style = TextStyleSpec(family = null, size = TEXT_SIZE, weight = REGULAR_WEIGHT, color = BLACK),
)

private fun boxNode(id: Int, children: List<DocumentNode> = emptyList()): DocumentNode.Box = DocumentNode.Box(
    id = id,
    x = 0f,
    y = 0f,
    width = VIEWPORT_SIZE,
    height = VIEWPORT_SIZE,
    children = children,
)

private fun scrollNode(id: Int, vararg children: DocumentNode): DocumentNode.Scroll = DocumentNode.Scroll(
    id = id,
    x = 0f,
    y = 0f,
    width = VIEWPORT_SIZE,
    height = COMPONENT_HEIGHT,
    orientation = DocumentNode.Scroll.Orientation.Vertical,
    contentWidth = VIEWPORT_SIZE,
    contentHeight = VIEWPORT_SIZE,
    children = children.toList(),
)

private fun componentNode(
    id: Int,
    measured: Boolean,
    slots: Map<String, SlotContent> = emptyMap(),
): DocumentNode.Component = DocumentNode.Component(
    id = id,
    x = 0f,
    y = 0f,
    width = VIEWPORT_SIZE,
    height = COMPONENT_HEIGHT,
    maxWidth = VIEWPORT_SIZE,
    maxHeight = null,
    name = "Card",
    values = mapOf("title" to DataValue.Text(value = "Title $id")),
    callbacks = mapOf("onTap" to ActionId(value = "tap-$id")),
    slots = slots,
    measured = measured,
)

class MeasuredDocumentTest {
    @Test
    fun `given a document with no components, when measured, then it returns an equal document`() {
        // Arrange
        val document = ScreenDocument(
            root = boxNode(
                id = ROOT_ID,
                children = listOf(
                    textNode(id = 2),
                    DocumentNode.Scroll(
                        id = 3,
                        x = 0f,
                        y = 0f,
                        width = ITEM_SIZE,
                        height = ITEM_SIZE,
                        orientation = DocumentNode.Scroll.Orientation.Vertical,
                        contentWidth = ITEM_SIZE,
                        contentHeight = VIEWPORT_SIZE,
                        children = listOf(textNode(id = 4)),
                    ),
                ),
            ),
        )

        // Act
        val actual = document.withEveryComponentMeasured()

        // Assert
        assertEquals(expected = document, actual = actual)
        assertSame(expected = document, actual = actual)
    }

    @Test
    fun `given nested unmeasured components in slots and switchers, when measured, then all are measured`() {
        // Arrange
        val innerUnmeasured = componentNode(id = 5, measured = false)
        val untouchedSibling = textNode(id = 6, text = "Keep")
        val slotBox = boxNode(id = 7, children = listOf(innerUnmeasured, untouchedSibling))
        val slot = SlotContent(
            width = VIEWPORT_SIZE,
            height = COMPONENT_HEIGHT,
            space = SlotSpace(minWidth = 0f, maxWidth = VIEWPORT_SIZE, minHeight = 0f, maxHeight = null),
            nodes = listOf(slotBox),
        )
        val outerUnmeasured = componentNode(id = 4, measured = false, slots = mapOf("content" to slot))
        val switcher = DocumentNode.Switcher(
            id = 3,
            x = 0f,
            y = 0f,
            width = VIEWPORT_SIZE,
            height = COMPONENT_HEIGHT,
            selected = 0,
            largestWidth = VIEWPORT_SIZE,
            largestHeight = COMPONENT_HEIGHT,
            variants = listOf(
                listOf(outerUnmeasured),
                listOf(componentNode(id = 8, measured = false)),
            ),
        )
        val unchangedBox = boxNode(id = 2, children = listOf(textNode(id = 9)))
        val scrollWithUnmeasured = scrollNode(id = 10, componentNode(id = 11, measured = false))
        val document = ScreenDocument(
            root = boxNode(id = ROOT_ID, children = listOf(unchangedBox, switcher, scrollWithUnmeasured)),
        )

        // Act
        val actual = document.withEveryComponentMeasured()

        // Assert
        val actualSwitcher = actual.root.children[1] as DocumentNode.Switcher
        val actualOuter = actualSwitcher.variants[0][0] as DocumentNode.Component
        val actualSlotBox = actualOuter.slots.getValue(key = "content").nodes[0] as DocumentNode.Box
        val actualInner = actualSlotBox.children[0] as DocumentNode.Component
        val actualVariantTwo = actualSwitcher.variants[1][0] as DocumentNode.Component
        val actualScroll = actual.root.children[2] as DocumentNode.Scroll
        val actualScrollComp = actualScroll.children[0] as DocumentNode.Component
        assertTrue(actual = actualOuter.measured)
        assertTrue(actual = actualInner.measured)
        assertTrue(actual = actualVariantTwo.measured)
        assertTrue(actual = actualScrollComp.measured)
        val expectedSlotBox = slotBox.copy(children = listOf(innerUnmeasured.copy(measured = true), untouchedSibling))
        val expectedOuter = outerUnmeasured.copy(
            measured = true,
            slots = mapOf("content" to slot.copy(nodes = listOf(expectedSlotBox))),
        )
        assertEquals(expected = expectedOuter, actual = actualOuter)
        assertSame(expected = unchangedBox, actual = actual.root.children[0])
        assertSame(expected = untouchedSibling, actual = actualSlotBox.children[1])
    }

    @Test
    fun `given 1000 rows, when measured, then every component is measured`() {
        // Arrange
        val rows = (1..ROW_COUNT).map { index ->
            boxNode(
                id = index * 2,
                children = listOf(componentNode(id = index * 2 + 1, measured = index % 2 == 0)),
            )
        }
        val wideDocument = ScreenDocument(root = boxNode(id = ROOT_ID, children = rows))

        // Act
        val actualWide = wideDocument.withEveryComponentMeasured()

        // Assert
        assertEquals(expected = ROW_COUNT, actual = actualWide.root.children.size)
        actualWide.root.children.forEach { child ->
            val actualRow = child as DocumentNode.Box
            val actualComp = actualRow.children[0] as DocumentNode.Component
            assertTrue(actual = actualComp.measured)
        }
    }

    @Test
    fun `given 1000 rows with already measured rows, when measured, then already measured rows are reused`() {
        // Arrange
        val rows = (1..ROW_COUNT).map { index ->
            boxNode(
                id = index * 2,
                children = listOf(componentNode(id = index * 2 + 1, measured = index % 2 == 0)),
            )
        }
        val wideDocument = ScreenDocument(root = boxNode(id = ROOT_ID, children = rows))

        // Act
        val actualWide = wideDocument.withEveryComponentMeasured()

        // Assert
        val expectedReusedIndexes = rows.indices.filter { index -> (index + 1) % 2 == 0 }
        val actualReusedIndexes = actualWide.root.children.indices.filter { index ->
            actualWide.root.children[index] === rows[index]
        }
        assertEquals(expected = expectedReusedIndexes, actual = actualReusedIndexes)
    }

    @Test
    fun `given a chain at the nesting limit, when measured, then it is fully measured`() {
        // Arrange
        var deepChild: DocumentNode = componentNode(id = DEEP_CHAIN_DEPTH + 1, measured = false)
        for (depth in DEEP_CHAIN_DEPTH downTo 2) {
            deepChild = boxNode(id = depth, children = listOf(deepChild))
        }
        val deepDocument = ScreenDocument(root = boxNode(id = ROOT_ID, children = listOf(deepChild)))

        // Act
        val actualDeep = deepDocument.withEveryComponentMeasured()

        // Assert
        var cursor: DocumentNode = actualDeep.root
        while (cursor is DocumentNode.Box) {
            cursor = cursor.children.single()
        }
        assertTrue(actual = (cursor as DocumentNode.Component).measured)
    }
}
