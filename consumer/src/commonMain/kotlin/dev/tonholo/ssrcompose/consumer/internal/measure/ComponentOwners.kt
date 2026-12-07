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
    private val shown: ShownComponents,
    latest: ScreenDocument,
    toPixels: (Float) -> Int,
) {
    constructor(
        shown: ScreenDocument?,
        latest: ScreenDocument,
        shownComponentIds: Set<Int>,
        toPixels: (Float) -> Int,
    ) : this(
        shown = ShownComponents(document = shown, composedIds = shownComponentIds),
        latest = latest,
        toPixels = toPixels,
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

    private val shownComponents = shown.document?.root?.depthFirst { it.drawnChildrenWithSlots }
        ?.filterIsInstance<DocumentNode.Component>()
        ?.filter { it.id in shown.composedIds }
        ?.associateBy { it.id }
        .orEmpty()

    private val shownOwners = mutableSetOf<Int>()
    val offScreenComponents = collectOffScreen(root = latest.root, stateLedIds = shown.stateLedIds, toPixels = toPixels)
        .neededForMeasurement()

    private val offScreenIds = offScreenComponents.mapTo(mutableSetOf()) { it.node.id }

    fun measuresOffScreen(id: Int) = id in offScreenIds

    /** The node measured on the shown screen, when that tree owns [id]. */
    fun shownNode(id: Int) = shownComponents[id]?.takeIf { id in shownOwners }

    fun composedShownNode(id: Int) = shownComponents[id]

    fun isStateLed(id: Int) = id in shown.stateLedIds && id in shownComponents

    fun ownerOf(id: Int) = if (id in shownOwners) Tree.Shown else Tree.OffScreen

    private fun collectOffScreen(root: DocumentNode, stateLedIds: Set<Int>, toPixels: (Float) -> Int) = buildList {
        val shownInputs = shownComponents.mapValues { (_, node) -> node.input(toPixels = toPixels) }
        val pending = ArrayDeque<Visit>()
        pending.addLast(element = Visit(node = root, placement = Placement.Root))
        while (pending.isNotEmpty()) {
            val (node, placement) = pending.removeLast()
            when (node) {
                is DocumentNode.Component if node.id in shownComponents &&
                    (node.id in stateLedIds || shownInputs[node.id] == node.input(toPixels = toPixels) &&
                        !node.requestsFreshSlotSpace(shown = shownComponents[node.id])) -> {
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

    private fun List<OffScreenComponent>.neededForMeasurement() = run {
        val needed = mutableSetOf<Int>()
        for ((node, placement) in asReversed()) {
            if (node.measured && node.id !in needed) continue
            needed.add(element = node.id)
            if (placement is Placement.OffScreenParent) needed.add(element = placement.componentId)
        }
        filter { it.node.id in needed }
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

/** The shown document, its live instances and the ids allowed to answer after an input change. */
internal class ShownComponents(
    val document: ScreenDocument?,
    val composedIds: Set<Int>,
    val stateLedIds: Set<Int> = emptySet(),
)

private fun DocumentNode.Component.requestsFreshSlotSpace(shown: DocumentNode.Component?) =
    !measured && shown?.slots?.any { (name, slot) -> slot.space != null && slots[name]?.space == null } == true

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
