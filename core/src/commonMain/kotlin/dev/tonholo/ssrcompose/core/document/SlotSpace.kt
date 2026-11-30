package dev.tonholo.ssrcompose.core.document

import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import dev.tonholo.ssrcompose.core.document.internal.requireMeasure
import dev.tonholo.ssrcompose.core.document.internal.requireMinWithinMax
import kotlinx.serialization.Serializable

/**
 * The space in dp an app component gives one of its slots. A null maximum is unbounded.
 *
 * @throws IllegalArgumentException when a minimum or maximum is not finite, negative or above 100,000 dp, or a
 * minimum is above its maximum.
 */
@InternalSsrComposeApi
@Serializable
public data class SlotSpace(
    val maxWidth: Float?,
    val maxHeight: Float?,
    val minWidth: Float = 0f,
    val minHeight: Float = 0f,
) {
    init {
        maxWidth?.let { requireMeasure(value = it, what = "slot max width") }
        maxHeight?.let { requireMeasure(value = it, what = "slot max height") }
        requireMeasure(value = minWidth, what = "slot min width")
        requireMeasure(value = minHeight, what = "slot min height")
        requireMinWithinMax(min = minWidth, max = maxWidth, what = "slot min width")
        requireMinWithinMax(min = minHeight, max = maxHeight, what = "slot min height")
    }
}
