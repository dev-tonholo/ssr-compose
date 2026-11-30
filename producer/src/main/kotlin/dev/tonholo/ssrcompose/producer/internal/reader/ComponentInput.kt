package dev.tonholo.ssrcompose.producer.internal.reader

import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.message.ActionId

/**
 * The laid-out size in dp of one slot content sent by a component, used in [ComponentInput].
 */
internal data class SlotSize(
    val width: Float,
    val height: Float,
)

/**
 * Everything about a component that can change how the device measures it: its [name], [values], [callbacks],
 * constraints in dp, the name and size of each slot content it sends, and the screen's [measuringContext].
 */
internal data class ComponentInput(
    val name: String,
    val values: Map<String, DataValue>,
    val callbacks: Map<String, ActionId>,
    val minWidth: Float,
    val maxWidth: Float?,
    val minHeight: Float,
    val maxHeight: Float?,
    val slots: Map<String, SlotSize>,
    val measuringContext: Long,
)
