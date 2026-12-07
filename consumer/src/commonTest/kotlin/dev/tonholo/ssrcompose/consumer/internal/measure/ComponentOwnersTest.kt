package dev.tonholo.ssrcompose.consumer.internal.measure

import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.message.ActionId
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals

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
    fun `given no shown document, when listing off-screen copies, then only asked components are included`() {
        // Arrange
        val latest = screen(component(), component(id = 2, measured = false))

        // Act
        val owners = owners(shown = null, latest = latest, composed = emptySet())

        // Assert
        assertEquals(expected = listOf(2), actual = owners.offScreenComponents.map { it.node.id })
    }

    @Test
    fun `given an asked leaf, when listing copies, then only its off-screen chain is kept`() {
        // Arrange
        val leaf = component(id = 3, measured = false)
        val parent = component(id = 2, slots = mapOf("body" to slot(nodes = listOf(leaf))))
        val grandparent = component(slots = mapOf("body" to slot(nodes = listOf(parent))))
        val measured = component(id = 4, slots = mapOf("body" to slot(nodes = listOf(component(id = 5)))))

        // Act
        val copies = owners(shown = null, latest = screen(grandparent, measured), composed = emptySet())
            .offScreenComponents

        // Assert
        assertEquals(expected = listOf(grandparent.id, parent.id, leaf.id), actual = copies.map { it.node.id })
    }

    private fun owners(shown: ScreenDocument?, latest: ScreenDocument, composed: Set<Int>) =
        ComponentOwners(shown = shown, latest = latest, shownComponentIds = composed, toPixels = Float::roundToInt)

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
