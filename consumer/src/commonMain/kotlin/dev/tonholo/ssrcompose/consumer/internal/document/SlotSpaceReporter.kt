package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.ui.unit.Constraints

/**
 * One composed copy of the slot [slot] of component [componentId]. Two copies are never equal.
 * A copy composed after another one of the same component has the higher [compositionOrder].
 */
internal class SlotCopy(val componentId: Int, val slot: String, val compositionOrder: Long)

/** Hears about the space each live copy of a slot gets. */
internal interface SlotSpaceReporter {
    /** [copy] was measured under [constraints] in pixels. */
    fun slotMeasured(copy: SlotCopy, constraints: Constraints)

    /** [copy] left the composition. */
    fun slotGone(copy: SlotCopy)
}
