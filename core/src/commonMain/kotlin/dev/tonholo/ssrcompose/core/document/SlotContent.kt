package dev.tonholo.ssrcompose.core.document

import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import dev.tonholo.ssrcompose.core.document.internal.requireSize
import kotlinx.serialization.Serializable

/**
 * The server content of one slot of an app component, laid out by the producer in [space], the space the device
 * reported for the slot, null when it reported none. [nodes] are placed from the slot's top-left corner. Sizes are
 * in dp.
 */
@InternalSsrComposeApi
@Serializable
public data class SlotContent(
    val width: Float,
    val height: Float,
    val space: SlotSpace? = null,
    val nodes: List<DocumentNode>,
) {
    init {
        requireSize(value = width, what = "slot width")
        requireSize(value = height, what = "slot height")
    }
}
