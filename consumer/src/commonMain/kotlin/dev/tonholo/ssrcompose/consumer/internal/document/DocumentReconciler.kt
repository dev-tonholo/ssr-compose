package dev.tonholo.ssrcompose.consumer.internal.document

import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.SlotContent

/**
 * Result of reconciling a received [ScreenDocument] against the held [AppliedDocument].
 * [confirmed] is the document to show once a pending screen is confirmed, and null for a screen that is not pending.
 */
internal data class ReconcileResult(
    val applied: AppliedDocument,
    val changes: DocumentChanges,
    val confirmed: AppliedDocument? = null,
)

/** Reconciles each received [ScreenDocument] against the held [AppliedDocument], reusing unchanged subtrees. */
internal object DocumentReconciler {
    fun reconcile(
        held: AppliedDocument?,
        received: ScreenDocument,
        density: Float,
        pending: Boolean = false,
    ): ReconcileResult {
        val preOrder = collectPreOrder(root = received.root)
        val reconciledById = HashMap<Int, DocumentNode>(preOrder.size)
        val changedNodes = HashSet<Int>()
        val changedComponentIds = HashSet<Int>()
        for (entry in preOrder.asReversed()) {
            val heldNode = held?.nodesById?.get(key = entry.node.id)
            val reconciled = reconcileNode(node = entry.node, heldNode = heldNode, reconciledById = reconciledById)
            reconciledById[reconciled.id] = reconciled
            if (reconciled !== heldNode) {
                changedNodes.add(element = reconciled.id)
                if (reconciled is DocumentNode.Component) changedComponentIds.add(element = reconciled.id)
            }
        }
        val result = assembleReconcileResult(
            state = ReconciledTreeState(
                held = held,
                received = received,
                density = density,
                preOrder = preOrder,
                reconciledById = reconciledById,
                changedNodes = changedNodes,
                changedComponentIds = changedComponentIds,
            ),
        )
        return if (pending) result.copy(confirmed = result.applied.confirmedByReindexing()) else result
    }
}

private fun collectPreOrder(root: DocumentNode): List<PendingEntry> {
    val stack = ArrayDeque<PendingEntry>()
    val result = ArrayList<PendingEntry>()
    stack.addLast(element = PendingEntry(node = root, slotParent = null, onDrawPath = true))
    while (stack.isNotEmpty()) {
        val entry = stack.removeLast()
        result.add(element = entry)
        when (val node = entry.node) {
            is DocumentNode.Text -> Unit
            is DocumentNode.Box -> node.children.asReversed().forEach { child ->
                stack.addLast(
                    element = PendingEntry(
                        node = child,
                        slotParent = entry.slotParent,
                        onDrawPath = entry.onDrawPath,
                    ),
                )
            }
            is DocumentNode.Scroll -> node.children.asReversed().forEach { child ->
                stack.addLast(
                    element = PendingEntry(
                        node = child,
                        slotParent = entry.slotParent,
                        onDrawPath = entry.onDrawPath,
                    ),
                )
            }
            is DocumentNode.Switcher -> for (index in node.variants.indices.reversed()) {
                val variantOnDrawPath = entry.onDrawPath && index == node.selected
                node.variants[index].asReversed().forEach { child ->
                    stack.addLast(
                        element = PendingEntry(
                            node = child,
                            slotParent = entry.slotParent,
                            onDrawPath = variantOnDrawPath,
                        ),
                    )
                }
            }
            is DocumentNode.Component -> node.slots.entries.toList().asReversed().forEach { [slotName, slotContent] ->
                val childParent = SlotParent(componentId = node.id, slotName = slotName)
                slotContent.nodes.asReversed().forEach { child ->
                    stack.addLast(
                        element = PendingEntry(node = child, slotParent = childParent, onDrawPath = entry.onDrawPath),
                    )
                }
            }
        }
    }
    return result
}

private fun reconcileNode(
    node: DocumentNode,
    heldNode: DocumentNode?,
    reconciledById: Map<Int, DocumentNode>,
): DocumentNode = when (node) {
    is DocumentNode.Text if heldNode is DocumentNode.Text && node == heldNode -> heldNode
    is DocumentNode.Text -> node
    is DocumentNode.Box -> reconcileBox(node = node, heldNode = heldNode, reconciledById = reconciledById)
    is DocumentNode.Scroll -> reconcileScroll(node = node, heldNode = heldNode, reconciledById = reconciledById)
    is DocumentNode.Switcher -> reconcileSwitcher(node = node, heldNode = heldNode, reconciledById = reconciledById)
    is DocumentNode.Component -> reconcileComponent(node = node, heldNode = heldNode, reconciledById = reconciledById)
}

private fun reconcileBox(
    node: DocumentNode.Box,
    heldNode: DocumentNode?,
    reconciledById: Map<Int, DocumentNode>,
): DocumentNode.Box {
    val heldBox = heldNode as? DocumentNode.Box
    val nextChildren = reconcileNodeList(
        nodes = node.children,
        heldNodes = heldBox?.children,
        reconciledById = reconciledById,
    )
    val candidate = if (nextChildren === node.children) node else node.copy(children = nextChildren)
    return if (heldBox != null && nextChildren === heldBox.children && candidate == heldBox) heldBox else candidate
}

private fun reconcileScroll(
    node: DocumentNode.Scroll,
    heldNode: DocumentNode?,
    reconciledById: Map<Int, DocumentNode>,
): DocumentNode.Scroll {
    val heldScroll = heldNode as? DocumentNode.Scroll
    val nextChildren = reconcileNodeList(
        nodes = node.children,
        heldNodes = heldScroll?.children,
        reconciledById = reconciledById,
    )
    val candidate = if (nextChildren === node.children) node else node.copy(children = nextChildren)
    return if (heldScroll != null && nextChildren === heldScroll.children && candidate == heldScroll) {
        heldScroll
    } else {
        candidate
    }
}

private fun reconcileSwitcher(
    node: DocumentNode.Switcher,
    heldNode: DocumentNode?,
    reconciledById: Map<Int, DocumentNode>,
): DocumentNode.Switcher {
    val heldSwitcher = heldNode as? DocumentNode.Switcher
    val nextVariants = reconcileVariants(
        variants = node.variants,
        heldVariants = heldSwitcher?.variants,
        reconciledById = reconciledById,
    )
    val candidate = if (nextVariants === node.variants) node else node.copy(variants = nextVariants)
    return if (heldSwitcher != null && nextVariants === heldSwitcher.variants && candidate == heldSwitcher) {
        heldSwitcher
    } else {
        candidate
    }
}

private fun reconcileComponent(
    node: DocumentNode.Component,
    heldNode: DocumentNode?,
    reconciledById: Map<Int, DocumentNode>,
): DocumentNode.Component {
    val heldComp = heldNode as? DocumentNode.Component
    val nextSlots = reconcileSlots(
        slots = node.slots,
        heldSlots = heldComp?.slots,
        reconciledById = reconciledById,
    )
    val candidate = if (nextSlots === node.slots) node else node.copy(slots = nextSlots)
    return if (heldComp != null && nextSlots === heldComp.slots && candidate == heldComp) heldComp else candidate
}

private fun reconcileNodeList(
    nodes: List<DocumentNode>,
    heldNodes: List<DocumentNode>?,
    reconciledById: Map<Int, DocumentNode>,
): List<DocumentNode> {
    val comparable = heldNodes?.takeIf { it.size == nodes.size }
    val changed = IntArray(size = comparable?.size ?: 0)
    var changedCount = 0
    var matchesReceived = true
    val result = ArrayList<DocumentNode>(nodes.size)
    val heldIterator = comparable?.iterator()
    for (original in nodes) {
        val reconciled = reconciledById.getValue(key = original.id)
        if (reconciled !== original) matchesReceived = false
        if (heldIterator != null && reconciled !== heldIterator.next()) changed[changedCount++] = result.size
        result.add(element = reconciled)
    }
    return when {
        comparable != null && changedCount == 0 -> comparable
        comparable != null && changedCount < nodes.size ->
            ReconciledNodes(nodes = result, previous = comparable, changed = changed.copyOf(newSize = changedCount))
        matchesReceived -> nodes
        else -> result
    }
}

private fun reconcileVariants(
    variants: List<List<DocumentNode>>,
    heldVariants: List<List<DocumentNode>>?,
    reconciledById: Map<Int, DocumentNode>,
): List<List<DocumentNode>> {
    var matchesHeld = heldVariants != null && heldVariants.size == variants.size
    var matchesReceived = true
    val result = ArrayList<List<DocumentNode>>(variants.size)
    val heldIterator = heldVariants?.iterator()
    for (originalVariant in variants) {
        val heldVariant = if (heldIterator != null && heldIterator.hasNext()) heldIterator.next() else null
        val nextVariant = reconcileNodeList(
            nodes = originalVariant,
            heldNodes = heldVariant,
            reconciledById = reconciledById,
        )
        if (nextVariant !== originalVariant) matchesReceived = false
        if (matchesHeld && nextVariant !== heldVariant) matchesHeld = false
        result.add(element = nextVariant)
    }
    return when {
        heldVariants != null && matchesHeld -> heldVariants
        matchesReceived -> variants
        else -> result
    }
}

private fun reconcileSlots(
    slots: Map<String, SlotContent>,
    heldSlots: Map<String, SlotContent>?,
    reconciledById: Map<Int, DocumentNode>,
): Map<String, SlotContent> {
    var matchesHeld = heldSlots != null && heldSlots.size == slots.size
    var matchesReceived = true
    val result = LinkedHashMap<String, SlotContent>(slots.size)
    val heldEntries = heldSlots?.entries?.iterator()
    for ([name, slot] in slots) {
        val heldEntry = if (heldEntries != null && heldEntries.hasNext()) heldEntries.next() else null
        val heldSlot = heldSlots?.get(key = name)
        val nextSlot = reconcileSlotContent(slot = slot, heldSlot = heldSlot, reconciledById = reconciledById)
        if (nextSlot !== slot) matchesReceived = false
        val matchesOrder = heldEntry != null && heldEntry.key == name
        if (matchesHeld && (!matchesOrder || nextSlot !== heldEntry.value)) matchesHeld = false
        result[name] = nextSlot
    }
    return when {
        heldSlots != null && matchesHeld -> heldSlots
        matchesReceived -> slots
        else -> result
    }
}

private fun reconcileSlotContent(
    slot: SlotContent,
    heldSlot: SlotContent?,
    reconciledById: Map<Int, DocumentNode>,
): SlotContent {
    val nextNodes = reconcileNodeList(
        nodes = slot.nodes,
        heldNodes = heldSlot?.nodes,
        reconciledById = reconciledById,
    )
    val candidate = if (nextNodes === slot.nodes) slot else slot.copy(nodes = nextNodes)
    return if (heldSlot != null && nextNodes === heldSlot.nodes && candidate == heldSlot) heldSlot else candidate
}
