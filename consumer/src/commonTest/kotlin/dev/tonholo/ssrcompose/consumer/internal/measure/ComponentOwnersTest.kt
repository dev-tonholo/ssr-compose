package dev.tonholo.ssrcompose.consumer.internal.measure

import dev.tonholo.ssrcompose.consumer.internal.document.DocumentReconciler
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.message.ActionId
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

private const val LARGE_COMPONENT_COUNT = 1_000
private const val SLIGHT_WIDTH_CHANGE = 50.1f
private const val ASKED_MIN_WIDTH = 5f
private const val UNRELATED_MIN_WIDTH = 10f
private const val CHANGED_MAX_WIDTH = 40f

class ComponentOwnersTest {
    @Test
    fun `given equal pixel input, when ownership is queried, then shown owns the component`() {
        // Arrange
        val shown = component(slots = mapOf("body" to slot()))
        val latest = shown.copy(maxWidth = 50.1f)

        // Act
        val owner = owners(shown = screen(shown), latest = screen(latest), composed = setOf(shown.id))
            .ownerOf(id = latest.id)

        // Assert
        assertEquals(expected = ComponentOwners.Tree.Shown, actual = owner)
    }

    @Test
    fun `given a changed value, when ownership is queried, then offscreen owns the component`() {
        // Arrange
        val shown = component(slots = mapOf("body" to slot()))
        val latest = shown.copy(values = mapOf("label" to DataValue.Text(value = "changed")))

        // Act
        val owner = owners(shown = screen(shown), latest = screen(latest), composed = setOf(shown.id))
            .ownerOf(id = latest.id)

        // Assert
        assertEquals(expected = ComponentOwners.Tree.OffScreen, actual = owner)
    }

    @Test
    fun `given a changed constraint, when ownership is queried, then offscreen owns the component`() {
        // Arrange
        val shown = component(slots = mapOf("body" to slot()))
        val latest = shown.copy(maxWidth = 51f)

        // Act
        val owner = owners(shown = screen(shown), latest = screen(latest), composed = setOf(shown.id))
            .ownerOf(id = latest.id)

        // Assert
        assertEquals(expected = ComponentOwners.Tree.OffScreen, actual = owner)
    }

    @Test
    fun `given a changed minimum width, when ownership is queried, then offscreen owns the component`() {
        // Arrange
        val shown = component(slots = mapOf("body" to slot()))
        val latest = shown.copy(minWidth = 1f)

        // Act
        val owner = owners(shown = screen(shown), latest = screen(latest), composed = setOf(shown.id))
            .ownerOf(id = latest.id)

        // Assert
        assertEquals(expected = ComponentOwners.Tree.OffScreen, actual = owner)
    }

    @Test
    fun `given a changed minimum height, when ownership is queried, then offscreen owns the component`() {
        // Arrange
        val shown = component(slots = mapOf("body" to slot()))
        val latest = shown.copy(minHeight = 1f)

        // Act
        val owner = owners(shown = screen(shown), latest = screen(latest), composed = setOf(shown.id))
            .ownerOf(id = latest.id)

        // Assert
        assertEquals(expected = ComponentOwners.Tree.OffScreen, actual = owner)
    }

    @Test
    fun `given a changed maximum height, when ownership is queried, then offscreen owns the component`() {
        // Arrange
        val shown = component(slots = mapOf("body" to slot()))
        val latest = shown.copy(maxHeight = 51f)

        // Act
        val owner = owners(shown = screen(shown), latest = screen(latest), composed = setOf(shown.id))
            .ownerOf(id = latest.id)

        // Assert
        assertEquals(expected = ComponentOwners.Tree.OffScreen, actual = owner)
    }

    @Test
    fun `given a changed slot height, when ownership is queried, then offscreen owns the component`() {
        // Arrange
        val shown = component(slots = mapOf("body" to slot()))
        val latest = shown.copy(slots = mapOf("body" to slot(height = 11f)))

        // Act
        val owner = owners(shown = screen(shown), latest = screen(latest), composed = setOf(shown.id))
            .ownerOf(id = latest.id)

        // Assert
        assertEquals(expected = ComponentOwners.Tree.OffScreen, actual = owner)
    }

    @Test
    fun `given changed callbacks, when ownership is queried, then offscreen owns the component`() {
        // Arrange
        val shown = component(slots = mapOf("body" to slot()))
        val latest = shown.copy(callbacks = mapOf("onClick" to ActionId(value = "changed")))

        // Act
        val owner = owners(shown = screen(shown), latest = screen(latest), composed = setOf(shown.id))
            .ownerOf(id = latest.id)

        // Assert
        assertEquals(expected = ComponentOwners.Tree.OffScreen, actual = owner)
    }

    @Test
    fun `given a changed component name, when ownership is queried, then offscreen owns the component`() {
        // Arrange
        val shown = component(slots = mapOf("body" to slot()))
        val latest = shown.copy(name = "Panel")

        // Act
        val owner = owners(shown = screen(shown), latest = screen(latest), composed = setOf(shown.id))
            .ownerOf(id = latest.id)

        // Assert
        assertEquals(expected = ComponentOwners.Tree.OffScreen, actual = owner)
    }

    @Test
    fun `given a changed slot size, when ownership is queried, then offscreen owns the component`() {
        // Arrange
        val shown = component(slots = mapOf("body" to slot()))
        val latest = shown.copy(slots = mapOf("body" to slot(width = 11f)))

        // Act
        val owner = owners(shown = screen(shown), latest = screen(latest), composed = setOf(shown.id))
            .ownerOf(id = latest.id)

        // Assert
        assertEquals(expected = ComponentOwners.Tree.OffScreen, actual = owner)
    }

    @Test
    fun `given a changed slot name, when ownership is queried, then offscreen owns the component`() {
        // Arrange
        val shown = component(slots = mapOf("body" to slot()))
        val latest = shown.copy(slots = mapOf("footer" to slot()))

        // Act
        val owner = owners(shown = screen(shown), latest = screen(latest), composed = setOf(shown.id))
            .ownerOf(id = latest.id)

        // Assert
        assertEquals(expected = ComponentOwners.Tree.OffScreen, actual = owner)
    }

    @Test
    fun `given a new id, when ownership is queried, then offscreen owns the component`() {
        // Arrange
        val shown = component(slots = mapOf("body" to slot()))
        val latest = shown.copy(id = 2)

        // Act
        val owner = owners(shown = screen(shown), latest = screen(latest), composed = setOf(shown.id))
            .ownerOf(id = latest.id)

        // Assert
        assertEquals(expected = ComponentOwners.Tree.OffScreen, actual = owner)
    }

    @Test
    fun `given an uncomposed component, when ownership is queried, then offscreen owns the component`() {
        // Arrange
        val shown = component(slots = mapOf("body" to slot()))
        val latest = shown

        // Act
        val owner = owners(shown = screen(shown), latest = screen(latest), composed = emptySet())
            .ownerOf(id = latest.id)

        // Assert
        assertEquals(expected = ComponentOwners.Tree.OffScreen, actual = owner)
    }

    @Test
    fun `given mixed owners, when listing off-screen copies, then each has its placement`() {
        // Arrange
        val nested = component(id = 3, measured = false)
        val inner = component(id = 2, slots = mapOf("inner" to slot(nodes = listOf(nested))))
        val outer = component(slots = mapOf("body" to slot(nodes = listOf(inner))))
        val latest = screen(outer, component(id = 4, measured = false))

        // Act
        val copies = owners(shown = screen(outer), latest = latest, composed = setOf(outer.id)).offScreenComponents

        // Assert
        assertEquals(
            expected = mapOf(
                inner.id to ComponentOwners.Placement.ShownSlot(componentId = outer.id, name = "body"),
                nested.id to ComponentOwners.Placement.OffScreenParent(componentId = inner.id),
                4 to ComponentOwners.Placement.Root,
            ),
            actual = copies.associate { it.node.id to it.placement },
        )
    }

    @Test
    fun `given a wrapped slot component, when listing off-screen copies, then it keeps the shown slot`() {
        // Arrange
        val nested = component(id = 2, measured = false)
        val wrapper = DocumentNode.Box(
            id = 3,
            x = 0f,
            y = 0f,
            width = 20f,
            height = 20f,
            children = listOf(nested),
        )
        val shown = component(slots = mapOf("body" to slot(nodes = listOf(wrapper))))

        // Act
        val copies = owners(shown = screen(shown), latest = screen(shown), composed = setOf(shown.id))
            .offScreenComponents

        // Assert
        assertEquals(
            expected = ComponentOwners.Placement.ShownSlot(componentId = shown.id, name = "body"),
            actual = copies.single { it.node.id == nested.id }.placement,
        )
    }

    @Test
    fun `given no shown document, when listing off-screen copies, then every component is included`() {
        // Arrange
        val measured = component()
        val asked = component(id = 2, measured = false)
        val latest = screen(measured, asked)

        // Act
        val owners = owners(shown = null, latest = latest, composed = emptySet())

        // Assert
        assertEquals(expected = listOf(measured.id, asked.id), actual = owners.offScreenComponents.map { it.node.id })
    }

    @Test
    fun `given a changed leaf in a shown closed panel, when listing copies, then only its chain is kept`() {
        // Arrange
        val leaf = component(id = 3)
        val parent = component(id = 2, slots = mapOf("body" to slot(nodes = listOf(leaf))))
        val grandparent = component(slots = mapOf("body" to slot(nodes = listOf(parent))))
        val closed = component(id = 4, slots = mapOf("body" to slot(nodes = listOf(component(id = 5)))))
        val changedLeaf = leaf.copy(values = mapOf("label" to DataValue.Text(value = "changed")))
        val changedParent = parent.copy(slots = mapOf("body" to slot(nodes = listOf(changedLeaf))))
        val latest = screen(grandparent.copy(slots = mapOf("body" to slot(nodes = listOf(changedParent)))), closed)

        // Act
        val copies = owners(shown = screen(grandparent, closed), latest = latest, composed = setOf(closed.id))
            .offScreenComponents

        // Assert
        assertEquals(expected = listOf(grandparent.id, parent.id, leaf.id), actual = copies.map { it.node.id })
    }

    @Test
    fun `given one thousand composed components and one asked, when created, then unrelated inputs stay untouched`() {
        // Arrange
        val shownNodes = List(size = LARGE_COMPONENT_COUNT) { index ->
            val minWidth = if (index == 0) ASKED_MIN_WIDTH else UNRELATED_MIN_WIDTH
            component(id = index + 1).copy(minWidth = minWidth)
        }
        val latestNodes = shownNodes.toMutableList()
        latestNodes[0] = shownNodes[0].copy(maxWidth = SLIGHT_WIDTH_CHANGE, measured = false)
        val shownApplied = screen(*shownNodes.toTypedArray()).let { doc ->
            DocumentReconciler.reconcile(held = null, received = doc, density = 1f).applied
        }
        val latestApplied = screen(*latestNodes.toTypedArray()).let { doc ->
            DocumentReconciler.reconcile(held = shownApplied, received = doc, density = 1f).applied
        }
        val composed = shownNodes.mapTo(destination = HashSet()) { it.id }
        val convertedValues = HashSet<Float>()

        // Act
        val result = ComponentOwners(
            shown = shownApplied,
            latest = latestApplied,
            shownComponentIds = composed,
            toPixels = { dp ->
                convertedValues.add(element = dp)
                dp.roundToInt()
            },
            changedIds = latestApplied.componentIdsDifferingFrom(shown = shownApplied),
        )

        // Assert
        assertEquals(expected = ComponentOwners.Tree.Shown, actual = result.ownerOf(id = 1))
        assertFalse(actual = UNRELATED_MIN_WIDTH in convertedValues)
    }

    @Test
    fun `given a new component with slot content, when listing copies, then what is in its slots is listed`() {
        // Arrange
        val nested = component(id = 3)
        val wrapper = DocumentNode.Box(id = 4, x = 0f, y = 0f, width = 20f, height = 20f, children = listOf(nested))
        val panel = component(id = 2, slots = mapOf("body" to slot(nodes = listOf(wrapper))))
        val shown = DocumentReconciler.reconcile(held = null, received = screen(nested), density = 1f).applied
        val latest = DocumentReconciler.reconcile(held = shown, received = screen(panel), density = 1f).applied

        // Act
        val copies = ComponentOwners(
            shown = shown,
            latest = latest,
            shownComponentIds = emptySet(),
            toPixels = Float::roundToInt,
            changedIds = latest.componentIdsDifferingFrom(shown = shown),
        ).offScreenComponents

        // Assert
        assertEquals(expected = listOf(panel.id, nested.id), actual = copies.map { it.node.id })
    }

    @Test
    fun `given a shown closed panel, when another component changes, then nothing inside the panel is listed`() {
        // Arrange
        val inner = component(id = 3, slots = mapOf("body" to slot(nodes = listOf(component(id = 4)))))
        val panel = component(id = 2, slots = mapOf("body" to slot(nodes = listOf(inner))))
        val changed = component(id = 1)
        val latest = screen(changed.copy(values = mapOf("label" to DataValue.Text(value = "changed"))), panel)

        // Act
        val copies = owners(shown = screen(changed, panel), latest = latest, composed = setOf(changed.id, panel.id))
            .offScreenComponents

        // Assert
        assertEquals(expected = listOf(changed.id), actual = copies.map { it.node.id })
    }

    @Test
    fun `given one thousand shown components and one changed, when listing copies, then only it is looked at`() {
        // Arrange
        val shownNodes = List(size = LARGE_COMPONENT_COUNT) { index ->
            val minWidth = if (index == 0) ASKED_MIN_WIDTH else UNRELATED_MIN_WIDTH
            component(id = index + 1).copy(minWidth = minWidth)
        }
        val changed = shownNodes.first().copy(maxWidth = CHANGED_MAX_WIDTH)
        val latestNodes = listOf(changed) + shownNodes.drop(n = 1)
        val shown = DocumentReconciler.reconcile(
            held = null,
            received = screen(*shownNodes.toTypedArray()),
            density = 1f,
        ).applied
        val latest = DocumentReconciler.reconcile(
            held = shown,
            received = screen(*latestNodes.toTypedArray()),
            density = 1f,
        ).applied
        val convertedValues = HashSet<Float>()

        // Act
        val changedIds = latest.componentIdsDifferingFrom(shown = shown)
        val copies = ComponentOwners(
            shown = shown,
            latest = latest,
            shownComponentIds = shownNodes.mapTo(destination = HashSet()) { it.id },
            toPixels = { dp ->
                convertedValues.add(element = dp)
                dp.roundToInt()
            },
            changedIds = changedIds,
        ).offScreenComponents

        // Assert
        assertEquals(expected = setOf(changed.id), actual = changedIds)
        assertEquals(expected = listOf(changed.id), actual = copies.map { it.node.id })
        assertFalse(actual = UNRELATED_MIN_WIDTH in convertedValues)
    }

    @Test
    fun `given an asked component in an inactive variant, when owners are created, then neither tree owns it`() {
        // Arrange
        val inactiveAsked = component(id = 2, measured = false)
        val active = component(id = 3, measured = true)
        val switcher = DocumentNode.Switcher(
            id = 10,
            x = 0f,
            y = 0f,
            width = 100f,
            height = 100f,
            largestWidth = 100f,
            largestHeight = 100f,
            selected = 0,
            variants = listOf(listOf(active), listOf(inactiveAsked)),
        )
        val latest = screen(switcher)

        // Act
        val result = owners(shown = latest, latest = latest, composed = setOf(active.id, inactiveAsked.id))

        // Assert
        assertFalse(actual = result.measuresOffScreen(id = inactiveAsked.id))
        assertNull(actual = result.shownNode(id = inactiveAsked.id))
        assertEquals(expected = emptyList(), actual = result.offScreenComponents)
    }

    @Test
    fun `given a measured component in an inactive variant on shown, when created, then shown does not own it`() {
        // Arrange
        val inactiveMeasured = component(id = 2, measured = true)
        val active = component(id = 3, measured = true)
        val switcher = DocumentNode.Switcher(
            id = 10,
            x = 0f,
            y = 0f,
            width = 100f,
            height = 100f,
            largestWidth = 100f,
            largestHeight = 100f,
            selected = 0,
            variants = listOf(listOf(active), listOf(inactiveMeasured)),
        )
        val latest = screen(switcher)

        // Act
        val result = owners(shown = latest, latest = latest, composed = setOf(active.id, inactiveMeasured.id))

        // Assert
        assertNull(actual = result.shownNode(id = inactiveMeasured.id))
        assertFalse(actual = result.measuresOffScreen(id = inactiveMeasured.id))
    }

    @Test
    fun `given off-screen parent with shown slot and sibling, when listed, then draw order is kept`() {
        // Arrange
        val tNode = component(id = 3, measured = false)
        val sNode = component(id = 2, slots = mapOf("inner" to slot(nodes = listOf(tNode))), measured = true)
        val uNode = component(id = 4, measured = false)
        val pNode = component(id = 1, slots = mapOf("body" to slot(nodes = listOf(sNode, uNode))), measured = true)
        val shown = screen(component(id = 1).copy(slots = mapOf("body" to slot(nodes = listOf(sNode)))))
        val latest = screen(pNode)

        // Act
        val copies = owners(shown = shown, latest = latest, composed = setOf(sNode.id))
            .offScreenComponents
            .map { it.node.id }

        // Assert
        assertEquals(expected = listOf(pNode.id, tNode.id, uNode.id), actual = copies)
    }

    @Test
    fun `given different selected variants with retained composed id, when created, then offscreen owns it`() {
        // Arrange
        val inactiveOnShown = component(id = 2, measured = true)
        val activeOnShown = component(id = 3, measured = true)
        val shown = screen(
            DocumentNode.Switcher(
                id = 10,
                x = 0f,
                y = 0f,
                width = 100f,
                height = 100f,
                largestWidth = 100f,
                largestHeight = 100f,
                selected = 1,
                variants = listOf(listOf(inactiveOnShown), listOf(activeOnShown)),
            ),
        )
        val askedOnLatest = inactiveOnShown.copy(measured = false)
        val latest = screen(
            DocumentNode.Switcher(
                id = 10,
                x = 0f,
                y = 0f,
                width = 100f,
                height = 100f,
                largestWidth = 100f,
                largestHeight = 100f,
                selected = 0,
                variants = listOf(listOf(askedOnLatest), listOf(activeOnShown)),
            ),
        )

        // Act
        val result = owners(shown = shown, latest = latest, composed = setOf(inactiveOnShown.id, activeOnShown.id))

        // Assert
        assertEquals(expected = ComponentOwners.Tree.OffScreen, actual = result.ownerOf(id = inactiveOnShown.id))
        assertNull(actual = result.shownNode(id = inactiveOnShown.id))
        assertEquals(expected = listOf(inactiveOnShown.id), actual = result.offScreenComponents.map { it.node.id })
    }

    private fun owners(shown: ScreenDocument?, latest: ScreenDocument, composed: Set<Int>): ComponentOwners {
        val shownApplied = shown?.let {
            DocumentReconciler.reconcile(held = null, received = it, density = 1f).applied
        }
        val latestApplied = DocumentReconciler.reconcile(held = shownApplied, received = latest, density = 1f).applied
        return ComponentOwners(
            shown = shownApplied,
            latest = latestApplied,
            shownComponentIds = composed,
            toPixels = Float::roundToInt,
            changedIds = latestApplied.componentIdsDifferingFrom(shown = shownApplied),
        )
    }

    private fun screen(vararg nodes: DocumentNode) = ScreenDocument(
        root = DocumentNode.Box(id = 0, x = 0f, y = 0f, width = 100f, height = 100f, children = nodes.toList()),
    )

    private fun component(id: Int = 1, slots: Map<String, SlotContent> = emptyMap(), measured: Boolean = true) =
        DocumentNode.Component(
            id = id,
            name = "Card",
            x = 0f,
            y = 0f,
            width = 10f,
            height = 10f,
            maxWidth = 50f,
            maxHeight = null,
            slots = slots,
            measured = measured,
        )

    private fun slot(width: Float = 10f, height: Float = 10f, nodes: List<DocumentNode> = emptyList()) =
        SlotContent(width = width, height = height, nodes = nodes)
}
