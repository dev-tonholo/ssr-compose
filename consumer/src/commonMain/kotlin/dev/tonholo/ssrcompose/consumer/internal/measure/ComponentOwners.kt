package dev.tonholo.ssrcompose.consumer.internal.measure

import dev.tonholo.ssrcompose.consumer.internal.document.AppliedDocument
import dev.tonholo.ssrcompose.consumer.internal.document.allChildren
import dev.tonholo.ssrcompose.consumer.internal.document.depthFirst
import dev.tonholo.ssrcompose.core.document.DocumentNode

/**
 * Ownership and placement for the components in one latest document.
 * [changedIds] are the components of [latest] that differ from the document on screen.
 */
internal class ComponentOwners(
    private val shown: ShownComponents,
    private val latest: AppliedDocument,
    private val toPixels: (Float) -> Int,
    private val changedIds: Set<Int>,
) {
    constructor(
        shown: AppliedDocument?,
        latest: AppliedDocument,
        shownComponentIds: Set<Int>,
        toPixels: (Float) -> Int,
        changedIds: Set<Int>,
    ) : this(
        shown = ShownComponents(applied = shown, composedIds = shownComponentIds),
        latest = latest,
        toPixels = toPixels,
        changedIds = changedIds,
    )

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

    private val owners = HashMap<Int, Tree>()

    val offScreenComponents: List<OffScreenComponent> = buildOffScreenComponents()

    private val offScreenIds: Set<Int> = offScreenComponents.mapTo(destination = HashSet()) { it.node.id }

    fun measuresOffScreen(id: Int): Boolean = id in offScreenIds

    /** The node measured on the shown screen, when that tree owns [id]. */
    fun shownNode(id: Int): DocumentNode.Component? =
        composedShownNode(id = id)?.takeIf { ownerOf(id = id) == Tree.Shown }

    fun composedShownNode(id: Int): DocumentNode.Component? =
        shown.applied?.takeIf { id in shown.composedIds && id in it.drawOrder }?.componentsById?.get(key = id)

    fun isStateLed(id: Int): Boolean = id in shown.stateLedIds && composedShownNode(id = id) != null

    fun ownerOf(id: Int): Tree = owners.getOrPut(key = id) { decideOwner(id = id) }

    private fun decideOwner(id: Int): Tree {
        val shownNode = composedShownNode(id = id)
        val latestNode = latest.componentsById[id]
        return when {
            id !in latest.drawOrder || shownNode == null || latestNode == null -> Tree.OffScreen
            id in shown.stateLedIds || latestNode === shownNode -> Tree.Shown
            shownNode.hasSameInputAs(other = latestNode, toPixels = toPixels) &&
                !latestNode.requestsFreshSlotSpace(shown = shownNode) -> Tree.Shown
            else -> Tree.OffScreen
        }
    }

    private fun buildOffScreenComponents(): List<OffScreenComponent> {
        val result = ArrayList<OffScreenComponent>()
        val seen = HashSet<Int>()
        latest.askedIds.forEach { id -> addOffScreenChain(id = id, seen = seen, destination = result) }
        changedIds.forEach { id -> addOffScreenChain(id = id, seen = seen, destination = result) }
        var next = 0
        while (next < result.size) {
            result[next++].node.forEachSlotComponent { child ->
                addOffScreenChain(id = child.id, seen = seen, destination = result)
            }
        }
        return result.sortedBy { component -> latest.drawOrder.getValue(key = component.node.id) }
    }

    private fun addOffScreenChain(
        id: Int,
        seen: MutableSet<Int>,
        destination: MutableList<OffScreenComponent>,
    ) {
        if (id !in latest.drawOrder || id in seen || ownerOf(id = id) == Tree.Shown) return
        var currentId: Int? = id
        while (currentId != null && currentId !in seen) {
            val node = latest.componentsById[currentId] ?: break
            val placement = placementOf(id = currentId)
            destination.add(element = OffScreenComponent(node = node, placement = placement))
            seen.add(element = currentId)
            currentId = (placement as? Placement.OffScreenParent)?.componentId
        }
    }

    private fun placementOf(id: Int): Placement {
        val parent = latest.slotParents[id] ?: return Placement.Root
        return when (ownerOf(id = parent.componentId)) {
            Tree.Shown -> Placement.ShownSlot(componentId = parent.componentId, name = parent.slotName)
            Tree.OffScreen -> Placement.OffScreenParent(componentId = parent.componentId)
        }
    }
}

/** The shown document, its live instances and the ids allowed to answer after an input change. */
internal class ShownComponents(
    val applied: AppliedDocument?,
    val composedIds: Set<Int>,
    val stateLedIds: Set<Int> = emptySet(),
)

/** Calls [action] for each component that a slot of this one holds with no other component in between. */
private fun DocumentNode.Component.forEachSlotComponent(action: (DocumentNode.Component) -> Unit) {
    slots.values.forEach { slot ->
        slot.nodes.forEach { node ->
            node.depthFirst { child -> if (child is DocumentNode.Component) emptyList() else child.allChildren }
                .filterIsInstance<DocumentNode.Component>()
                .forEach(action)
        }
    }
}

private fun DocumentNode.Component.requestsFreshSlotSpace(shown: DocumentNode.Component?): Boolean =
    !measured && shown?.slots?.any { [name, slot] -> slot.space != null && slots[name]?.space == null } == true

internal fun DocumentNode.Component.hasSameInputAs(
    other: DocumentNode.Component,
    toPixels: (Float) -> Int,
): Boolean = name == other.name &&
    slots.size == other.slots.size &&
    toPixels(minWidth) == toPixels(other.minWidth) &&
    toPixels(minHeight) == toPixels(other.minHeight) &&
    maxWidth?.let(toPixels) == other.maxWidth?.let(toPixels) &&
    maxHeight?.let(toPixels) == other.maxHeight?.let(toPixels) &&
    values == other.values &&
    callbacks == other.callbacks &&
    hasSameSlotSizesAs(other = other, toPixels = toPixels)

private fun DocumentNode.Component.hasSameSlotSizesAs(
    other: DocumentNode.Component,
    toPixels: (Float) -> Int,
): Boolean {
    for ([slotName, slot] in slots) {
        val otherSlot = other.slots[slotName]
        if (otherSlot == null ||
            toPixels(slot.width) != toPixels(otherSlot.width) ||
            toPixels(slot.height) != toPixels(otherSlot.height)
        ) {
            return false
        }
    }
    return true
}
