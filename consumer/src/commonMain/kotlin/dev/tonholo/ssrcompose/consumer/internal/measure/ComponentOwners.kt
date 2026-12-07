package dev.tonholo.ssrcompose.consumer.internal.measure

import dev.tonholo.ssrcompose.consumer.internal.document.depthFirst
import dev.tonholo.ssrcompose.consumer.internal.document.toComponentCall
import dev.tonholo.ssrcompose.consumer.internal.read.ComponentCall
import dev.tonholo.ssrcompose.consumer.internal.screen.drawnChildren
import dev.tonholo.ssrcompose.consumer.internal.screen.drawnChildrenWithSlots
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument

/** Ownership and placement for the components in one latest document. */
internal class ComponentOwners(
    shown: ScreenDocument?,
    latest: ScreenDocument,
    shownComponentIds: Set<Int>,
    toPixels: (Float) -> Int,
) {
    /** The tree allowed to report a component. */
    enum class Tree { Shown, OffScreen }

    /** Where an off-screen copy belongs. */
    sealed interface Placement {
        data object Root : Placement
        data class OffScreenParent(val componentId: Int) : Placement
        data class ShownSlot(val componentId: Int, val name: String) : Placement
    }

    /** A latest component and the context for its off-screen copy. */
    data class OffScreenComponent(val node: DocumentNode.Component, val placement: Placement)

    private val shownInputs = shown?.root?.depthFirst { it.drawnChildrenWithSlots }
        ?.filterIsInstance<DocumentNode.Component>()
        ?.filter { it.id in shownComponentIds }
        ?.associate { it.id to it.input(toPixels = toPixels) }
        .orEmpty()

    private val shownOwners = mutableSetOf<Int>()
    val offScreenComponents = collectOffScreen(root = latest.root, toPixels = toPixels)

    fun ownerOf(id: Int) = if (id in shownOwners) Tree.Shown else Tree.OffScreen

    private fun collectOffScreen(root: DocumentNode, toPixels: (Float) -> Int) = buildList {
        val pending = ArrayDeque<Visit>()
        pending.addLast(element = Visit(node = root, placement = Placement.Root))
        while (pending.isNotEmpty()) {
            val (node, placement) = pending.removeLast()
            when (node) {
                is DocumentNode.Component if shownInputs[node.id] == node.input(toPixels = toPixels) -> {
                    shownOwners.add(element = node.id)
                    pending.addSlotChildren(node = node, ownedByShown = true)
                }
                is DocumentNode.Component -> {
                    add(element = OffScreenComponent(node = node, placement = placement))
                    pending.addSlotChildren(node = node, ownedByShown = false)
                }
                else -> pending.addChildren(children = node.drawnChildren, placement = placement)
            }
        }
    }

    private fun ArrayDeque<Visit>.addSlotChildren(node: DocumentNode.Component, ownedByShown: Boolean) {
        for ((name, slot) in node.slots.entries.toList().asReversed()) {
            val placement = when (ownedByShown) {
                true -> Placement.ShownSlot(componentId = node.id, name = name)
                false -> Placement.OffScreenParent(componentId = node.id)
            }
            addChildren(children = slot.nodes, placement = placement)
        }
    }

    private fun ArrayDeque<Visit>.addChildren(children: List<DocumentNode>, placement: Placement) {
        for (child in children.asReversed()) {
            addLast(element = Visit(node = child, placement = placement))
        }
    }

    private data class Visit(val node: DocumentNode, val placement: Placement)
}

private fun DocumentNode.Component.input(toPixels: (Float) -> Int) = ComponentInput(
    call = toComponentCall(),
    constraints = PixelBounds(
        minWidth = toPixels(minWidth),
        minHeight = toPixels(minHeight),
        maxWidth = maxWidth?.let(toPixels),
        maxHeight = maxHeight?.let(toPixels),
    ),
    slots = slots.mapValues { (_, slot) -> PixelSize(width = toPixels(slot.width), height = toPixels(slot.height)) },
)

private data class ComponentInput(
    val call: ComponentCall,
    val constraints: PixelBounds,
    val slots: Map<String, PixelSize>,
)

private data class PixelBounds(val minWidth: Int, val minHeight: Int, val maxWidth: Int?, val maxHeight: Int?)

private data class PixelSize(val width: Int, val height: Int)
