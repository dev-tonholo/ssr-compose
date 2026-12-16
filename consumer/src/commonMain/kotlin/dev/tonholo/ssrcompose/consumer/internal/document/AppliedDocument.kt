package dev.tonholo.ssrcompose.consumer.internal.document

import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument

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
    val drawOrder: Map<Int, Int>,
    val measurable: MeasurableCheck,
    val confirmed: ScreenDocument,
)
