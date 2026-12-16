package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.ui.unit.Density
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.withEveryComponentMeasured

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
)

internal fun assembleReconcileResult(state: ReconciledTreeState): ReconcileResult {
    val indexed = indexNodes(preOrder = state.preOrder, reconciledById = state.reconciledById)
    val document = selectDocument(held = state.held, received = state.received, nodesById = indexed.nodesById)
    val measurable = checkMeasurable(
        held = state.held,
        density = state.density,
        changedNodes = state.changedNodes,
        nodesById = indexed.nodesById,
    )
    val confirmed = if (indexed.askedIds.isEmpty()) document else document.withEveryComponentMeasured()
    val leftComponentIds = departedComponents(held = state.held, componentsById = indexed.componentsById)
    return ReconcileResult(
        applied = AppliedDocument(
            document = document,
            nodesById = indexed.nodesById,
            componentsById = indexed.componentsById,
            slotParents = indexed.slotParents,
            askedIds = indexed.askedIds,
            drawOrder = indexed.drawOrder,
            measurable = measurable,
            confirmed = confirmed,
        ),
        changes = DocumentChanges(
            changedNodes = state.changedNodes,
            changedComponentIds = state.changedComponentIds,
            leftComponentIds = leftComponentIds,
        ),
    )
}

private fun indexNodes(
    preOrder: List<PendingEntry>,
    reconciledById: Map<Int, DocumentNode>,
): IndexedNodes {
    val nodesById = LinkedHashMap<Int, DocumentNode>(preOrder.size)
    val componentsById = LinkedHashMap<Int, DocumentNode.Component>()
    val slotParents = HashMap<Int, SlotParent>()
    val askedIds = ArrayList<Int>()
    val drawOrder = HashMap<Int, Int>()
    for ((val receivedNode = node, val slotParent, val onDrawPath) in preOrder) {
        val node = reconciledById.getValue(key = receivedNode.id)
        nodesById[node.id] = node
        if (node is DocumentNode.Component) {
            componentsById[node.id] = node
            if (slotParent != null) slotParents[node.id] = slotParent
            if (!node.measured) askedIds.add(element = node.id)
            if (onDrawPath) drawOrder[node.id] = drawOrder.size
        }
    }
    return IndexedNodes(
        nodesById = nodesById,
        componentsById = componentsById,
        slotParents = slotParents,
        askedIds = askedIds,
        drawOrder = drawOrder,
    )
}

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
