package dev.tonholo.ssrcompose.consumer.internal.document

import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.withEveryComponentMeasured

/**
 * A reconciled document with prebuilt indexes for O(1) lookup by id. Compared by object identity.
 * Only the reconciler builds instances.
 */
internal class AppliedDocument(
    val document: ScreenDocument,
    val nodesById: Map<Int, DocumentNode>,
    val componentsById: Map<Int, DocumentNode.Component>,
    val slotParents: Map<Int, SlotParent>,
    val askedIds: List<Int>,
    /** Component ids on the draw path mapped to their pre-order draw index, iterated in draw order. */
    val drawOrder: Map<Int, Int>,
    /** The index of each scroll that is not inside a component slot, by node id. */
    val scrollIndexes: Map<Int, ScrollIndex>,
    /** The ids of the switchers at every depth, also inside variants that are not selected. */
    val switcherIds: Set<Int>,
    val measurable: MeasurableCheck,
    /** The switchers, or null when the document holds none. */
    val switchers: SwitcherDescription?,
) {
    /** The ids of the switchers at every depth, also inside variants that are not selected. */
    val switcherIds: Set<Int> get() = switchers?.switcherIds.orEmpty()

    /** The ids in [drawOrder] that [shown] does not draw, or holds as another node. */
    fun componentIdsDifferingFrom(shown: AppliedDocument?): Set<Int> =
        drawOrder.keys.filterTo(destination = HashSet()) { id ->
            shown == null || id !in shown.drawOrder || componentsById[id] !== shown.componentsById[id]
        }

    /** Returns this document with every component marked measured and [askedIds] cleared. */
    fun asConfirmed(): AppliedDocument {
        if (askedIds.isEmpty()) return this
        val confirmed = document.withEveryComponentMeasured()
        val nextNodesById = LinkedHashMap<Int, DocumentNode>(nodesById.size)
        val nextComponentsById = LinkedHashMap<Int, DocumentNode.Component>(componentsById.size)
        confirmed.root.depthFirst(childrenOf = DocumentNode::allChildren).forEach { node ->
            nextNodesById[node.id] = node
            if (node is DocumentNode.Component) nextComponentsById[node.id] = node
        }
        return AppliedDocument(
            document = confirmed,
            nodesById = nextNodesById,
            componentsById = nextComponentsById,
            slotParents = slotParents,
            askedIds = emptyList(),
            drawOrder = drawOrder,
            scrollIndexes = scrollIndexes,
            switcherIds = switcherIds,
            measurable = measurable,
            switchers = switchers,
        )
    }
}
