package dev.tonholo.ssrcompose.consumer.testing

import dev.tonholo.ssrcompose.consumer.internal.document.ComponentSlots

private const val SCOPE_COMPONENT_ID = 2

/** The slot holder of a scope made by hand, with no slot content. */
internal fun emptyComponentSlots() = ComponentSlots(componentId = SCOPE_COMPONENT_ID, host = FakeSlotHost())
