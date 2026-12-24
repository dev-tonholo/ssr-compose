package dev.tonholo.ssrcompose.consumer.internal.document

import dev.tonholo.ssrcompose.consumer.testing.ROOT_ID
import dev.tonholo.ssrcompose.consumer.testing.ROOT_SIDE_DP
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.core.testing.RandomDocuments
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

private const val DEFAULT_DENSITY = 1f
private const val HIGH_DENSITY = 4f
private const val ITEM_HEIGHT = 24f
private const val SMALL_VIEWPORT_DP = 100f
private const val RANDOM_SEED = 42
private const val RANDOM_COUNT = 25
private const val DEEP_CHAIN_DEPTH = 128
private const val SCROLL_CONTENT_LIMIT_AT_DENSITY_3_DP = 5_592_405f

private fun textNode(id: Int, text: String = "Text $id"): DocumentNode.Text = DocumentNode.Text(
    id = id,
    x = 0f,
    y = 0f,
    width = ROOT_SIDE_DP,
    height = ITEM_HEIGHT,
    text = text,
    style = plainStyle(),
)

private fun boxNode(id: Int, vararg children: DocumentNode, x: Float = 0f): DocumentNode.Box = DocumentNode.Box(
    id = id,
    x = x,
    y = 0f,
    width = ROOT_SIDE_DP,
    height = ROOT_SIDE_DP,
    children = children.toList(),
)

private fun scrollNode(
    id: Int,
    contentHeight: Float = ROOT_SIDE_DP,
    vararg children: DocumentNode,
): DocumentNode.Scroll = DocumentNode.Scroll(
    id = id,
    x = 0f,
    y = 0f,
    width = SMALL_VIEWPORT_DP,
    height = SMALL_VIEWPORT_DP,
    orientation = DocumentNode.Scroll.Orientation.Vertical,
    contentWidth = SMALL_VIEWPORT_DP,
    contentHeight = contentHeight,
    children = children.toList(),
)

private fun switcherNode(
    id: Int,
    variants: List<List<DocumentNode>>,
): DocumentNode.Switcher = DocumentNode.Switcher(
    id = id,
    x = 0f,
    y = 0f,
    width = ROOT_SIDE_DP,
    height = ROOT_SIDE_DP,
    selected = 0,
    largestWidth = ROOT_SIDE_DP,
    largestHeight = ROOT_SIDE_DP,
    variants = variants,
)

private fun allFiveKindsDocument(leafText: String): ScreenDocument {
    val slotScrollComp = componentNode(id = 17, name = "ScrollBadge")
    val slotScroll = scrollNode(id = 10, children = arrayOf(textNode(id = 11, text = "InSlotScroll"), slotScrollComp))
    val slotSwitcher = switcherNode(
        id = 12,
        variants = listOf(
            listOf(componentNode(id = 13, name = "Badge")),
            listOf(textNode(id = 14, text = "AltBadge")),
        ),
    )
    val slotContent = SlotContent(
        width = ROOT_SIDE_DP,
        height = ROOT_SIDE_DP,
        nodes = listOf(slotScroll, slotSwitcher),
    )
    val unchangedComp = componentNode(id = 9, name = "Card").copy(slots = mapOf("content" to slotContent))
    val unchangedSwitcher = switcherNode(
        id = 6,
        variants = listOf(listOf(textNode(id = 7, text = "VarA")), listOf(textNode(id = 8, text = "VarB"))),
    )
    val unchangedBox = boxNode(
        id = 2,
        textNode(id = 3, text = "Static"),
        scrollNode(id = 4, children = arrayOf(textNode(id = 5, text = "ScrollItem"))),
        unchangedSwitcher,
        unchangedComp,
    )
    return documentOf(unchangedBox, boxNode(id = 15, textNode(id = 16, text = leafText)))
}

class DocumentReconcilerTest {
    @Test
    fun `given no held document, when reconciled, then every node and component is marked changed`() {
        // Arrange
        val child = textNode(id = 2)
        val comp = componentNode(id = 3, name = "Card")
        val received = documentOf(child, comp)

        // Act
        val result = DocumentReconciler.reconcile(held = null, received = received, density = DEFAULT_DENSITY)

        // Assert
        assertEquals(expected = received, actual = result.applied.document)
        assertEquals(expected = setOf(ROOT_ID, 2, 3), actual = result.changes.changedNodes)
        assertEquals(expected = setOf(3), actual = result.changes.changedComponentIds)
        assertEquals(expected = emptySet(), actual = result.changes.leftComponentIds)
    }

    @Test
    fun `given no held document, when reconciled, then node and component indexes are populated`() {
        // Arrange
        val child = textNode(id = 2)
        val comp = componentNode(id = 3, name = "Card")
        val received = documentOf(child, comp)

        // Act
        val result = DocumentReconciler.reconcile(held = null, received = received, density = DEFAULT_DENSITY)

        // Assert
        assertSame(expected = child, actual = result.applied.nodesById[2])
        assertSame(expected = comp, actual = result.applied.componentsById[3])
    }

    @Test
    fun `given no held document, when reconciled, then measurable check runs at the given density`() {
        // Arrange
        val child = textNode(id = 2)
        val comp = componentNode(id = 3, name = "Card")
        val received = documentOf(child, comp)

        // Act
        val result = DocumentReconciler.reconcile(held = null, received = received, density = DEFAULT_DENSITY)

        // Assert
        assertTrue(actual = result.applied.measurable.isMeasurable)
        assertEquals(expected = DEFAULT_DENSITY, actual = result.applied.measurable.density)
    }

    @Test
    fun `given two equal applied documents, when compared, then equality uses identity`() {
        // Arrange
        val doc = documentOf(textNode(id = 2))

        // Act
        val first = DocumentReconciler.reconcile(held = null, received = doc, density = DEFAULT_DENSITY).applied
        val second = DocumentReconciler.reconcile(held = null, received = doc, density = DEFAULT_DENSITY).applied

        // Assert
        assertNotEquals(illegal = first, actual = second)
    }

    @Test
    fun `given a changed leaf, when reconciled, then only its path gets new objects`() {
        // Arrange
        val heldLeaf = textNode(id = 4, text = "Old")
        val heldBranchA = boxNode(id = 2, heldLeaf)
        val heldBranchB = boxNode(id = 3, textNode(id = 5, text = "Same"))
        val heldDoc = documentOf(heldBranchA, heldBranchB)
        val held = DocumentReconciler.reconcile(held = null, received = heldDoc, density = DEFAULT_DENSITY).applied
        val next = documentOf(
            boxNode(id = 2, textNode(id = 4, text = "New")),
            boxNode(id = 3, textNode(id = 5, text = "Same")),
        )

        // Act
        val result = DocumentReconciler.reconcile(held = held, received = next, density = DEFAULT_DENSITY)

        // Assert
        assertEquals(expected = next, actual = result.applied.document)
        assertNotSame(illegal = held.document.root, actual = result.applied.document.root)
        assertNotSame(illegal = heldBranchA, actual = result.applied.document.root.children[0])
        assertSame(expected = heldBranchB, actual = result.applied.document.root.children[1])
        val reconciledBranchB = result.applied.nodesById.getValue(key = 3) as DocumentNode.Box
        assertSame(expected = heldBranchB.children, actual = reconciledBranchB.children)
        assertEquals(expected = setOf(ROOT_ID, 2, 4), actual = result.changes.changedNodes)
    }

    @Test
    fun `given all five node kinds and slot containers, when one leaf changes, then unchanged nodes are reused`() {
        // Arrange
        val heldDoc = allFiveKindsDocument(leafText = "Before")
        val held = DocumentReconciler.reconcile(held = null, received = heldDoc, density = DEFAULT_DENSITY).applied
        val nextDoc = allFiveKindsDocument(leafText = "After")

        // Act
        val result = DocumentReconciler.reconcile(held = held, received = nextDoc, density = DEFAULT_DENSITY)

        // Assert
        for (id in (2..14) + 17) {
            assertSame(expected = held.nodesById.getValue(key = id), actual = result.applied.nodesById[id])
        }
        val heldCard = held.componentsById.getValue(key = 9)
        val heldBadge = held.componentsById.getValue(key = 13)
        val heldScrollBadge = held.componentsById.getValue(key = 17)
        assertSame(expected = heldCard, actual = result.applied.componentsById[9])
        assertSame(expected = heldBadge, actual = result.applied.componentsById[13])
        assertSame(expected = heldScrollBadge, actual = result.applied.componentsById[17])
        assertEquals(
            expected = SlotParent(componentId = 9, slotName = "content"),
            actual = result.applied.slotParents[13],
        )
        assertEquals(
            expected = SlotParent(componentId = 9, slotName = "content"),
            actual = result.applied.slotParents[17],
        )
        assertEquals(expected = (1..17).toSet(), actual = result.applied.nodesById.keys)
        assertEquals(expected = setOf(9, 13, 17), actual = result.applied.componentsById.keys)
    }

    @Test
    fun `given a moved box with unchanged children, when reconciled, then it keeps its child list object`() {
        // Arrange
        val movedBox = boxNode(id = 3, textNode(id = 4))
        val heldDoc = documentOf(boxNode(id = 2, movedBox))
        val held = DocumentReconciler.reconcile(held = null, received = heldDoc, density = DEFAULT_DENSITY).applied
        val nextMoved = boxNode(id = 3, textNode(id = 4), x = 20f)
        val next = documentOf(nextMoved, boxNode(id = 2))

        // Act
        val result = DocumentReconciler.reconcile(held = held, received = next, density = DEFAULT_DENSITY)

        // Assert
        val reconciledMoved = result.applied.nodesById.getValue(key = 3) as DocumentNode.Box
        assertNotSame(illegal = movedBox, actual = reconciledMoved)
        assertSame(expected = movedBox.children, actual = reconciledMoved.children)
    }

    @Test
    fun `given children reconciled before, when one of them changes, then the new list names only its position`() {
        // Arrange
        val first = documentOf(textNode(id = 2), textNode(id = 3), textNode(id = 4))
        val second = documentOf(textNode(id = 2, text = "New"), textNode(id = 3), textNode(id = 4))
        val third = documentOf(textNode(id = 2, text = "New"), textNode(id = 3), textNode(id = 4, text = "New"))
        val shown = DocumentReconciler.reconcile(held = null, received = first, density = DEFAULT_DENSITY).applied
        val held = DocumentReconciler.reconcile(held = shown, received = second, density = DEFAULT_DENSITY).applied

        // Act
        val next = DocumentReconciler.reconcile(held = held, received = third, density = DEFAULT_DENSITY).applied

        // Assert
        val children = assertIs<ReconciledNodes>(value = next.document.root.children)
        assertContentEquals(
            expected = intArrayOf(2),
            actual = children.changesSince(list = held.document.root.children),
        )
    }

    @Test
    fun `given a component absent in received, when reconciled, then leftComponentIds contains it`() {
        // Arrange
        val kept = componentNode(id = 2, name = "Keep")
        val removed = componentNode(id = 3, name = "Drop")
        val heldDoc = documentOf(kept, removed)
        val held = DocumentReconciler.reconcile(held = null, received = heldDoc, density = DEFAULT_DENSITY).applied
        val next = documentOf(componentNode(id = 2, name = "Keep"))

        // Act
        val result = DocumentReconciler.reconcile(held = held, received = next, density = DEFAULT_DENSITY)

        // Assert
        assertEquals(expected = setOf(3), actual = result.changes.leftComponentIds)
        assertNull(actual = result.applied.componentsById[3])
    }

    @Test
    fun `given asked components in slots and switchers, when reconciled, then askedIds are in document order`() {
        // Arrange
        val innerAsked = componentNode(id = 5, name = "Inner").copy(measured = false)
        val bodySlot = SlotContent(
            width = ROOT_SIDE_DP,
            height = ITEM_HEIGHT,
            nodes = listOf(boxNode(id = 6, innerAsked)),
        )
        val outerAsked = componentNode(id = 4, name = "Outer").copy(
            measured = false,
            slots = mapOf("body" to bodySlot),
        )
        val switcher = switcherNode(
            id = 3,
            variants = listOf(listOf(outerAsked), listOf(componentNode(id = 7, name = "Alt").copy(measured = false))),
        )
        val firstAsked = componentNode(id = 2, name = "First").copy(measured = false)
        val received = documentOf(firstAsked, switcher)

        // Act
        val result = DocumentReconciler.reconcile(held = null, received = received, density = DEFAULT_DENSITY)

        // Assert
        assertEquals(expected = listOf(2, 4, 5, 7), actual = result.applied.askedIds)
        assertEquals(expected = SlotParent(componentId = 4, slotName = "body"), actual = result.applied.slotParents[5])
        assertNull(actual = result.applied.slotParents[4])
    }

    @Test
    fun `given a component with unchanged and changed slots, when reconciled, then unchanged slot is held`() {
        // Arrange
        val heldSlot = SlotContent(
            width = ROOT_SIDE_DP,
            height = ITEM_HEIGHT,
            nodes = listOf(textNode(id = 4, text = "Slot text")),
        )
        val oldChangedSlot = SlotContent(
            width = ROOT_SIDE_DP,
            height = ITEM_HEIGHT,
            nodes = listOf(textNode(id = 5, text = "Old")),
        )
        val heldComp = componentNode(id = 2, name = "Card")
            .copy(slots = mapOf("unchanged" to heldSlot, "changed" to oldChangedSlot))
        val heldDoc = documentOf(heldComp)
        val held = DocumentReconciler.reconcile(held = null, received = heldDoc, density = DEFAULT_DENSITY).applied
        val nextUnchanged = SlotContent(
            width = ROOT_SIDE_DP,
            height = ITEM_HEIGHT,
            nodes = listOf(textNode(id = 4, text = "Slot text")),
        )
        val nextChanged = SlotContent(
            width = ROOT_SIDE_DP,
            height = ITEM_HEIGHT,
            nodes = listOf(textNode(id = 5, text = "New")),
        )
        val updatedComp = componentNode(id = 2, name = "Card")
            .copy(slots = mapOf("unchanged" to nextUnchanged, "changed" to nextChanged))

        // Act
        val result = DocumentReconciler.reconcile(
            held = held,
            received = documentOf(updatedComp),
            density = DEFAULT_DENSITY,
        )

        // Assert
        val actualComp = result.applied.componentsById.getValue(key = 2)
        assertSame(expected = heldSlot, actual = actualComp.slots.getValue(key = "unchanged"))
        assertNotSame(illegal = heldComp, actual = actualComp)
    }

    @Test
    fun `given reordered slots with equal content, when reconciled, then askedIds and slots use new order`() {
        // Arrange
        val askedA = componentNode(id = 3, name = "A").copy(measured = false)
        val askedB = componentNode(id = 4, name = "B").copy(measured = false)
        val slotA = SlotContent(width = ROOT_SIDE_DP, height = ITEM_HEIGHT, nodes = listOf(askedA))
        val slotB = SlotContent(width = ROOT_SIDE_DP, height = ITEM_HEIGHT, nodes = listOf(askedB))
        val heldComp = componentNode(id = 2, name = "Card").copy(slots = linkedMapOf("A" to slotA, "B" to slotB))
        val heldDoc = documentOf(heldComp)
        val held = DocumentReconciler.reconcile(held = null, received = heldDoc, density = DEFAULT_DENSITY).applied
        val nextSlotB = SlotContent(
            width = ROOT_SIDE_DP,
            height = ITEM_HEIGHT,
            nodes = listOf(componentNode(id = 4, name = "B").copy(measured = false)),
        )
        val nextSlotA = SlotContent(
            width = ROOT_SIDE_DP,
            height = ITEM_HEIGHT,
            nodes = listOf(componentNode(id = 3, name = "A").copy(measured = false)),
        )
        val nextComp = componentNode(id = 2, name = "Card")
            .copy(slots = linkedMapOf("B" to nextSlotB, "A" to nextSlotA))

        // Act
        val result = DocumentReconciler.reconcile(
            held = held,
            received = documentOf(nextComp),
            density = DEFAULT_DENSITY,
        )

        // Assert
        val actualComp = result.applied.componentsById.getValue(key = 2)
        assertEquals(expected = listOf(4, 3), actual = result.applied.askedIds)
        assertEquals(expected = listOf("B", "A"), actual = actualComp.slots.keys.toList())
        assertSame(expected = slotB, actual = actualComp.slots.getValue(key = "B"))
        assertSame(expected = slotA, actual = actualComp.slots.getValue(key = "A"))
        assertNotSame(illegal = heldComp, actual = actualComp)
    }

    @Test
    fun `given a pending Screen with an asked component, when reconciled, then its confirmed form measures it`() {
        // Arrange
        val asked = componentNode(id = 2, name = "Card").copy(measured = false)
        val unchanged = textNode(id = 3, text = "Keep")
        val received = documentOf(asked, unchanged)
        val expectedConfirmed = documentOf(asked.copy(measured = true), unchanged)

        // Act
        val result = DocumentReconciler.reconcile(
            held = null,
            received = received,
            density = DEFAULT_DENSITY,
            pending = true,
        )

        // Assert
        val confirmed = assertNotNull(actual = result.confirmed)
        assertEquals(expected = expectedConfirmed, actual = confirmed.document)
        assertSame(expected = unchanged, actual = confirmed.document.root.children[1])
        assertEquals(expected = listOf(2), actual = result.applied.askedIds)
        assertFalse(actual = result.applied.componentsById.getValue(key = 2).measured)
    }

    @Test
    fun `given a pending Screen with nothing asked, when reconciled, then its confirmed form is its applied object`() {
        // Arrange
        val measured = componentNode(id = 2, name = "Card").copy(measured = true)
        val received = documentOf(measured, textNode(id = 3, text = "Keep"))

        // Act
        val result = DocumentReconciler.reconcile(
            held = null,
            received = received,
            density = DEFAULT_DENSITY,
            pending = true,
        )

        // Assert
        assertSame(expected = result.applied, actual = result.confirmed)
    }

    @Test
    fun `given a pending Screen with components in slots, when reconciled, then confirmed maps hold its own nodes`() {
        // Arrange
        val inner = card(id = 4, measured = false)
        val middle = card(id = 3, "body" to listOf(inner), measured = false)
        val received = documentOf(card(id = 2, "body" to listOf(middle), measured = false), text(id = 5))

        // Act
        val result = DocumentReconciler.reconcile(
            held = null,
            received = received,
            density = DEFAULT_DENSITY,
            pending = true,
        )

        // Assert
        val confirmed = assertNotNull(actual = result.confirmed)
        val nodes = confirmed.document.root.depthFirst(childrenOf = DocumentNode::allChildren).toList()
        val components = nodes.filterIsInstance<DocumentNode.Component>()
        assertEquals(expected = listOf(true, true, true), actual = components.map { component -> component.measured })
        assertEquals(expected = emptyList(), actual = confirmed.askedIds)
        assertEquals(expected = nodes.map { node -> node.id }.toSet(), actual = confirmed.nodesById.keys)
        assertEquals(expected = setOf(2, 3, 4), actual = confirmed.componentsById.keys)
        nodes.forEach { node -> assertSame(expected = node, actual = confirmed.nodesById[node.id]) }
        components.forEach { node -> assertSame(expected = node, actual = confirmed.componentsById[node.id]) }
    }

    @Test
    fun `given a Screen that is not pending, when reconciled, then it has no confirmed form`() {
        // Arrange
        val asked = componentNode(id = 2, name = "Card").copy(measured = false)
        val received = documentOf(asked)

        // Act
        val result = DocumentReconciler.reconcile(held = null, received = received, density = DEFAULT_DENSITY)

        // Assert
        assertNull(actual = result.confirmed)
    }

    @Test
    fun `given an asked component in a slot under a scroll, when reconciled as pending, then only its paths change`() {
        // Arrange
        val asked = componentNode(id = 17, name = "ScrollBadge").copy(measured = false)
        val slotScroll = scrollNode(id = 10, children = arrayOf(textNode(id = 11, text = "InSlotScroll"), asked))
        val slotSwitcher = switcherNode(
            id = 12,
            variants = listOf(listOf(componentNode(id = 13, name = "Badge")), listOf(textNode(id = 14))),
        )
        val slotContent = SlotContent(
            width = ROOT_SIDE_DP,
            height = ITEM_HEIGHT,
            space = SlotSpace(maxWidth = ROOT_SIDE_DP, maxHeight = ITEM_HEIGHT),
            nodes = listOf(slotScroll, slotSwitcher),
        )
        val card = componentNode(id = 9, name = "Card").copy(slots = mapOf("content" to slotContent))
        val unchangedBox = boxNode(
            id = 2,
            textNode(id = 3, text = "Static"),
            scrollNode(id = 4, children = arrayOf(textNode(id = 5, text = "ScrollItem"))),
            switcherNode(id = 6, variants = listOf(listOf(textNode(id = 7)), listOf(textNode(id = 8)))),
        )
        val received = documentOf(unchangedBox, card)

        // Act
        val result = DocumentReconciler.reconcile(
            held = null,
            received = received,
            density = DEFAULT_DENSITY,
            pending = true,
        )

        // Assert
        val pending = result.applied
        val confirmed = assertNotNull(actual = result.confirmed)
        assertTrue(actual = confirmed.componentsById.values.all { component -> component.measured })
        assertEquals(expected = emptyList(), actual = confirmed.askedIds)
        assertEquals(expected = pending.nodesById.keys.toList(), actual = confirmed.nodesById.keys.toList())
        assertEquals(expected = pending.componentsById.keys.toList(), actual = confirmed.componentsById.keys.toList())
        assertSame(expected = confirmed.document.root, actual = confirmed.nodesById.getValue(key = ROOT_ID))
        assertSame(expected = unchangedBox, actual = confirmed.nodesById.getValue(key = 2))
        assertSame(expected = slotSwitcher, actual = confirmed.nodesById.getValue(key = 12))
        val confirmedSlot = confirmed.componentsById.getValue(key = 9).slots.getValue(key = "content")
        assertEquals(expected = slotContent.space, actual = confirmedSlot.space)
        assertEquals(expected = listOf(10, 12), actual = confirmedSlot.nodes.map { node -> node.id })
        assertSame(expected = slotSwitcher, actual = confirmedSlot.nodes[1])
        assertEquals(expected = pending.slotParents, actual = confirmed.slotParents)
        assertEquals(expected = pending.drawOrder, actual = confirmed.drawOrder)
        assertSame(
            expected = pending.scrollIndexes.getValue(key = 4),
            actual = confirmed.scrollIndexes.getValue(key = 4),
        )
        assertSame(expected = pending.measurable, actual = confirmed.measurable)
    }

    @Test
    fun `given a density change with identical nodes, when reconciled, then every node is checked`() {
        // Arrange
        val scroll = scrollNode(id = 2, contentHeight = SCROLL_CONTENT_LIMIT_AT_DENSITY_3_DP)
        val doc = documentOf(scroll)
        val held = DocumentReconciler.reconcile(held = null, received = doc, density = DEFAULT_DENSITY).applied
        assertTrue(actual = held.measurable.isMeasurable)

        // Act
        val result = DocumentReconciler.reconcile(held = held, received = doc, density = HIGH_DENSITY)

        // Assert
        assertEquals(expected = emptySet(), actual = result.changes.changedNodes)
        assertFalse(actual = result.applied.measurable.isMeasurable)
        assertEquals(expected = HIGH_DENSITY, actual = result.applied.measurable.density)
    }

    @Test
    fun `given same density with unchanged unmeasurable scroll and changed text, when reconciled, then unmeasurable`() {
        // Arrange
        val unmeasurableScroll = scrollNode(id = 2, contentHeight = SCROLL_CONTENT_LIMIT_AT_DENSITY_3_DP)
        val heldDoc = documentOf(unmeasurableScroll, textNode(id = 3, text = "Before"))
        val held = DocumentReconciler.reconcile(held = null, received = heldDoc, density = HIGH_DENSITY).applied
        assertFalse(actual = held.measurable.isMeasurable)
        val nextDoc = documentOf(
            scrollNode(id = 2, contentHeight = SCROLL_CONTENT_LIMIT_AT_DENSITY_3_DP),
            textNode(id = 3, text = "After"),
        )

        // Act
        val result = DocumentReconciler.reconcile(held = held, received = nextDoc, density = HIGH_DENSITY)

        // Assert
        assertEquals(expected = setOf(ROOT_ID, 3), actual = result.changes.changedNodes)
        assertFalse(actual = result.applied.measurable.isMeasurable)
    }

    @Test
    fun `given same density and measurable held document, when changed node is unmeasurable, then unmeasurable`() {
        // Arrange
        val heldDoc = documentOf(scrollNode(id = 2, contentHeight = DEFAULT_DENSITY))
        val held = DocumentReconciler.reconcile(held = null, received = heldDoc, density = HIGH_DENSITY).applied
        assertTrue(actual = held.measurable.isMeasurable)
        val nextDoc = documentOf(scrollNode(id = 2, contentHeight = SCROLL_CONTENT_LIMIT_AT_DENSITY_3_DP))

        // Act
        val result = DocumentReconciler.reconcile(held = held, received = nextDoc, density = HIGH_DENSITY)

        // Assert
        assertEquals(expected = setOf(ROOT_ID, 2), actual = result.changes.changedNodes)
        assertFalse(actual = result.applied.measurable.isMeasurable)
    }

    @Test
    fun `given two change steps from reconcile, when joined with plus, then combined changes track net transitions`() {
        // Arrange
        val docA = documentOf(componentNode(id = 2, name = "A"), componentNode(id = 3, name = "B"))
        val docB = documentOf(componentNode(id = 2, name = "A2"), componentNode(id = 4, name = "C"))
        val docC = documentOf(componentNode(id = 2, name = "A2"), componentNode(id = 3, name = "B"))
        val heldA = DocumentReconciler.reconcile(held = null, received = docA, density = DEFAULT_DENSITY).applied
        val stepOne = DocumentReconciler.reconcile(held = heldA, received = docB, density = DEFAULT_DENSITY)
        val stepTwo = DocumentReconciler.reconcile(held = stepOne.applied, received = docC, density = DEFAULT_DENSITY)

        // Act
        val combined = stepOne.changes + stepTwo.changes

        // Assert
        assertEquals(expected = setOf(ROOT_ID, 2, 3, 4), actual = combined.changedNodes)
        assertEquals(expected = setOf(2, 3, 4), actual = combined.changedComponentIds)
        assertEquals(expected = setOf(4), actual = combined.leftComponentIds)
    }

    @Test
    fun `given random and probe screen documents, when reconciled, then reconciled document equals decoded`() {
        // Arrange
        val generator = RandomDocuments(seed = RANDOM_SEED)
        val documents = buildList<ScreenDocument> {
            repeat(times = RANDOM_COUNT) { add(element = generator.document()) }
            add(element = rowsProbeDocument(tick = 1L))
            add(element = rowsProbeDocument(tick = 2L))
            add(element = nodesProbeDocument(tick = 1L))
            add(element = nodesProbeDocument(tick = 2L))
            add(element = homeProbeDocument(tick = 1L))
            add(element = homeProbeDocument(tick = 2L))
        }
        var held: AppliedDocument? = null

        // Act
        val results = documents.map { received ->
            val result = DocumentReconciler.reconcile(held = held, received = received, density = DEFAULT_DENSITY)
            held = result.applied
            received to result.applied.document
        }

        // Assert
        for ([received, reconciled] in results) {
            assertEquals(expected = received, actual = reconciled)
        }
    }

    @Test
    fun `given a 129-node chain, when reconciled, then it succeeds without overflow`() {
        // Arrange
        var deep: DocumentNode = componentNode(id = DEEP_CHAIN_DEPTH + 1, name = "Leaf").copy(
            values = mapOf("tick" to DataValue.WholeNumber(value = 1L)),
        )
        for (depth in DEEP_CHAIN_DEPTH downTo 2) {
            deep = boxNode(id = depth, deep)
        }
        val first = ScreenDocument(root = boxNode(id = ROOT_ID, deep))
        var deepUpdated: DocumentNode = componentNode(id = DEEP_CHAIN_DEPTH + 1, name = "Leaf").copy(
            values = mapOf("tick" to DataValue.WholeNumber(value = 2L)),
        )
        for (depth in DEEP_CHAIN_DEPTH downTo 2) {
            deepUpdated = boxNode(id = depth, deepUpdated)
        }
        val second = ScreenDocument(root = boxNode(id = ROOT_ID, deepUpdated))
        val held = DocumentReconciler.reconcile(held = null, received = first, density = DEFAULT_DENSITY).applied

        // Act
        val result = DocumentReconciler.reconcile(held = held, received = second, density = DEFAULT_DENSITY)

        // Assert
        assertEquals(expected = second, actual = result.applied.document)
        assertEquals(expected = DEEP_CHAIN_DEPTH + 1, actual = result.changes.changedNodes.size)
    }

    @Test
    fun `given a component in an inactive variant, when reconciled, then drawOrder omits it until selected`() {
        // Arrange
        val firstVariant = componentNode(id = 2, name = "Card").copy(width = 50f, height = 50f, maxWidth = 50f)
        val secondVariant = componentNode(id = 3, name = "Badge").copy(width = 50f, height = 50f, maxWidth = 50f)
        val switcher = DocumentNode.Switcher(
            id = 10,
            x = 0f,
            y = 0f,
            width = 100f,
            height = 100f,
            largestWidth = 200f,
            largestHeight = 200f,
            selected = 0,
            variants = listOf(listOf(firstVariant), listOf(secondVariant)),
        )
        val firstDoc = ScreenDocument(root = boxNode(id = ROOT_ID, switcher))
        val secondDoc = ScreenDocument(root = boxNode(id = ROOT_ID, switcher.copy(selected = 1)))

        // Act
        val firstApplied = DocumentReconciler.reconcile(
            held = null,
            received = firstDoc,
            density = DEFAULT_DENSITY,
        ).applied
        val secondApplied = DocumentReconciler.reconcile(
            held = firstApplied,
            received = secondDoc,
            density = DEFAULT_DENSITY,
        ).applied

        // Assert
        assertEquals(expected = mapOf(firstVariant.id to 0), actual = firstApplied.drawOrder)
        assertEquals(expected = mapOf(secondVariant.id to 0), actual = secondApplied.drawOrder)
    }
}
