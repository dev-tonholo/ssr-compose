package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.ui.unit.Density
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument

internal data class PendingEntry(
    val node: DocumentNode,
    val slotParent: SlotParent?,
    val onDrawPath: Boolean,
)

internal data class ReconciledTreeState(
    val held: AppliedDocument?,
    val received: ScreenDocument,
    val density: Float,
    val preOrder: List<PendingEntry>,
    val reconciledById: Map<Int, DocumentNode>,
    val changedNodes: Set<Int>,
    val changedComponentIds: Set<Int>,
)

private class IndexedNodes(
    val nodesById: Map<Int, DocumentNode>,
    val componentsById: Map<Int, DocumentNode.Component>,
    val slotParents: Map<Int, SlotParent>,
    val askedIds: List<Int>,
    val drawOrder: Map<Int, Int>,
    val scrollIndexes: Map<Int, ScrollIndex>,
    val switcherIds: Set<Int>,
)

internal fun assembleReconcileResult(state: ReconciledTreeState): ReconcileResult {
    val indexed = indexNodes(held = state.held, preOrder = state.preOrder, reconciledById = state.reconciledById)
    val document = selectDocument(held = state.held, received = state.received, nodesById = indexed.nodesById)
    val measurable = checkMeasurable(
        held = state.held,
        density = state.density,
        changedNodes = state.changedNodes,
        nodesById = indexed.nodesById,
    )
    val leftComponentIds = departedComponents(held = state.held, componentsById = indexed.componentsById)
    return ReconcileResult(
        applied = AppliedDocument(
            document = document,
            nodesById = indexed.nodesById,
            componentsById = indexed.componentsById,
            slotParents = indexed.slotParents,
            askedIds = indexed.askedIds,
            drawOrder = indexed.drawOrder,
            scrollIndexes = indexed.scrollIndexes,
            switcherIds = indexed.switcherIds,
            measurable = measurable,
            switchers = if (indexed.switcherIds.isNotEmpty()) SwitcherDescription.of(root = document.root) else null,
        ),
        changes = DocumentChanges(
            changedNodes = state.changedNodes,
            changedComponentIds = state.changedComponentIds,
            leftComponentIds = leftComponentIds,
        ),
    )
}

private fun indexNodes(
    held: AppliedDocument?,
    preOrder: List<PendingEntry>,
    reconciledById: Map<Int, DocumentNode>,
): IndexedNodes {
    val nodesById = LinkedHashMap<Int, DocumentNode>(preOrder.size)
    val componentsById = LinkedHashMap<Int, DocumentNode.Component>()
    val slotParents = HashMap<Int, SlotParent>()
    val askedIds = ArrayList<Int>()
    val drawOrder = LinkedHashMap<Int, Int>()
    val scrollIndexes = HashMap<Int, ScrollIndex>()
    val switcherIds = HashSet<Int>()
    for ((val receivedNode = node, val slotParent, val onDrawPath) in preOrder) {
        val node = reconciledById.getValue(key = receivedNode.id)
        nodesById[node.id] = node
        if (node is DocumentNode.Switcher) switcherIds.add(element = node.id)
        if (node is DocumentNode.Component) {
            componentsById[node.id] = node
            if (slotParent != null) slotParents[node.id] = slotParent
            if (!node.measured) askedIds.add(element = node.id)
            if (onDrawPath) drawOrder[node.id] = drawOrder.size
        }
        if (node is DocumentNode.Scroll && slotParent == null) {
            scrollIndexes[node.id] = held?.reusableScrollIndex(node = node) ?: ScrollIndex.of(scroll = node)
        }
    }
    return IndexedNodes(
        nodesById = nodesById,
        componentsById = componentsById,
        slotParents = slotParents,
        askedIds = askedIds,
        drawOrder = drawOrder,
        scrollIndexes = scrollIndexes,
        switcherIds = switcherIds,
    )
}

private fun AppliedDocument.reusableScrollIndex(node: DocumentNode.Scroll): ScrollIndex? =
    scrollIndexes[node.id]?.takeIf { index -> nodesById[node.id] === node || index.matches(scroll = node) }

private fun selectDocument(
    held: AppliedDocument?,
    received: ScreenDocument,
    nodesById: Map<Int, DocumentNode>,
): ScreenDocument {
    val root = nodesById.getValue(key = received.root.id) as DocumentNode.Box
    return when {
        root === received.root -> received
        held != null && root === held.document.root -> held.document
        else -> ScreenDocument(root = root)
    }
}

private fun departedComponents(
    held: AppliedDocument?,
    componentsById: Map<Int, DocumentNode.Component>,
): Set<Int> = if (held == null) {
    emptySet()
} else {
    held.componentsById.keys.filterTo(destination = HashSet()) { id -> id !in componentsById }
}

private fun checkMeasurable(
    held: AppliedDocument?,
    density: Float,
    changedNodes: Set<Int>,
    nodesById: Map<Int, DocumentNode>,
): MeasurableCheck {
    val composeDensity = Density(density = density)
    val checkChangedOnly = held != null && held.measurable.density == density && held.measurable.isMeasurable
    val isMeasurable = if (checkChangedOnly) {
        changedNodes.all { id -> composeDensity.canMeasure(node = nodesById.getValue(key = id)) }
    } else {
        nodesById.values.all { node -> composeDensity.canMeasure(node = node) }
    }
    return MeasurableCheck(density = density, isMeasurable = isMeasurable)
}
