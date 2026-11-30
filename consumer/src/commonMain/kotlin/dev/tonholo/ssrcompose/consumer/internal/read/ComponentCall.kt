package dev.tonholo.ssrcompose.consumer.internal.read

import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.message.ActionId

/**
 * The values, callbacks, and given slot names of a placed component, used for reading and equality comparison.
 */
internal data class ComponentCall(
    val name: String,
    val values: Map<String, DataValue> = emptyMap(),
    val callbacks: Map<String, ActionId> = emptyMap(),
    val slotNames: Set<String> = emptySet(),
)
