package dev.tonholo.ssrcompose.consumer.internal.document

/** Identifies the enclosing component and slot name for a node placed inside a component slot. */
internal data class SlotParent(
    val componentId: Int,
    val slotName: String,
)
