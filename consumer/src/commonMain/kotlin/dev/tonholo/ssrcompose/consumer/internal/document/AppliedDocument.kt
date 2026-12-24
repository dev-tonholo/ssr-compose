package dev.tonholo.ssrcompose.consumer.internal.document

import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.DocumentPatch
import dev.tonholo.ssrcompose.core.document.IndexedDocument
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.withEveryComponentMeasured

/** A reconciled document with prebuilt indexes for O(1) lookup by id. Compared by object identity. */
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
    /** The switchers, or null when the document holds none. */
    val switchers: SwitcherDescription?,
) {
    val document: ScreenDocument get() = indexed.document

    val nodesById: Map<Int, DocumentNode> get() = indexed.nodesById

    /** The ids of the switchers at every depth, also inside variants that are not selected. */
    val switcherIds: Set<Int> get() = switchers?.switcherIds.orEmpty()

    /** The ids in [drawOrder] that [shown] does not draw, or holds as another node. */
    fun componentIdsDifferingFrom(shown: AppliedDocument?): Set<Int> =
        drawOrder.keys.filterTo(destination = HashSet()) { id ->
            shown == null || id !in shown.drawOrder || componentsById[id] !== shown.componentsById[id]
        }

    /**
     * Returns this document with every component marked measured and [askedIds] cleared.
     * Indexes the whole document again, which is the fast way when many components are asked.
     */
    fun confirmedByReindexing(): AppliedDocument {
        if (askedIds.isEmpty()) return this
        val confirmed = IndexedDocument.of(document = document.withEveryComponentMeasured())
        val confirmedComponentsById = componentsById.mapValues { [id, _] ->
            confirmed.nodesById.getValue(key = id) as DocumentNode.Component
        }
        return confirmedAs(indexed = confirmed, componentsById = confirmedComponentsById)
    }

    /**
     * Returns the same document as [confirmedByReindexing], made with a patch of the asked components,
     * which is the fast way when few components are asked.
     */
    fun confirmedByPatching(): AppliedDocument {
        if (askedIds.isEmpty()) return this
        val confirmed = indexed.patched(patch = DocumentPatch(nodes = askedIds.map(transform = ::measuredEntry)))
        val confirmedComponentsById = LinkedHashMap(componentsById)
        confirmed.changedNodes.values.forEach { node ->
            if (node is DocumentNode.Component) confirmedComponentsById[node.id] = node
        }
        return confirmedAs(indexed = confirmed.indexed, componentsById = confirmedComponentsById)
    }

    private fun confirmedAs(
        indexed: IndexedDocument,
        componentsById: Map<Int, DocumentNode.Component>,
    ) = AppliedDocument(
        indexed = indexed,
        componentsById = componentsById,
        slotParents = slotParents,
        askedIds = emptyList(),
        drawOrder = drawOrder,
        scrollIndexes = scrollIndexes,
        measurable = measurable,
        switchers = switchers,
    )

    private fun measuredEntry(id: Int): DocumentNode.Component {
        val component = componentsById.getValue(key = id)
        val emptySlots = component.slots.mapValues { [_, slot] -> slot.copy(nodes = emptyList()) }
        return component.copy(slots = emptySlots, measured = true)
    }
}
