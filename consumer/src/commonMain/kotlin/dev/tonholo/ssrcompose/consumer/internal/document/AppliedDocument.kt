package dev.tonholo.ssrcompose.consumer.internal.document

import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.DocumentPatch
import dev.tonholo.ssrcompose.core.document.IndexedDocument
import dev.tonholo.ssrcompose.core.document.ScreenDocument

/**
 * A reconciled document with prebuilt indexes for O(1) lookup by id. Compared by object identity.
 * Only the reconciler builds instances.
 */
internal class AppliedDocument(
    val indexed: IndexedDocument,
    val componentsById: Map<Int, DocumentNode.Component>,
    val slotParents: Map<Int, SlotParent>,
    val askedIds: List<Int>,
    /** Component ids on the draw path mapped to their pre-order draw index, iterated in draw order. */
    val drawOrder: Map<Int, Int>,
    /** The index of each scroll that is not inside a component slot, by node id. */
    val scrollIndexes: Map<Int, ScrollIndex>,
    val measurable: MeasurableCheck,
) {
    val document: ScreenDocument get() = indexed.document

    val nodesById: Map<Int, DocumentNode> get() = indexed.nodesById

    /** The ids in [drawOrder] that [shown] does not draw, or holds as another node. */
    fun componentIdsDifferingFrom(shown: AppliedDocument?): Set<Int> =
        drawOrder.keys.filterTo(destination = HashSet()) { id ->
            shown == null || id !in shown.drawOrder || componentsById[id] !== shown.componentsById[id]
        }

    /** Returns this document with every component marked measured and [askedIds] cleared. */
    fun asConfirmed(): AppliedDocument {
        if (askedIds.isEmpty()) return this
        val confirmed = indexed.patched(patch = DocumentPatch(nodes = askedIds.map(transform = ::measuredEntry)))
        val nextComponentsById = LinkedHashMap(componentsById)
        confirmed.changedNodes.values.forEach { node ->
            if (node is DocumentNode.Component) nextComponentsById[node.id] = node
        }
        return AppliedDocument(
            indexed = confirmed.indexed,
            componentsById = nextComponentsById,
            slotParents = slotParents,
            askedIds = emptyList(),
            drawOrder = drawOrder,
            scrollIndexes = scrollIndexes,
            measurable = measurable,
        )
    }

    private fun measuredEntry(id: Int): DocumentNode.Component {
        val component = componentsById.getValue(key = id)
        val emptySlots = component.slots.mapValues { [_, slot] -> slot.copy(nodes = emptyList()) }
        return component.copy(slots = emptySlots, measured = true)
    }
}
