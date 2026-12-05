package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import dev.tonholo.ssrcompose.consumer.internal.document.SlotCopy
import dev.tonholo.ssrcompose.consumer.internal.document.SlotSpaceReporter

/** Latest component sizes, live slot spaces, and composed component ids for one tree. */
internal class MeasuredSizes : SlotSpaceReporter {
    private val sizes = HashMap<Int, IntSize>()
    private val slotSpaces = LiveSlotSpaces()
    private val composedCounts = HashMap<Int, Int>()
    private val listeners = LinkedHashSet<(id: Int) -> Unit>()

    /** The ids that currently have a recorded size in this tree. */
    val measuredIds: Set<Int>
        get() = sizes.keys.toSet()

    /** Adds a [listener] notified with a component id when its size or slot spaces change. */
    fun addListener(listener: (id: Int) -> Unit) {
        listeners.add(element = listener)
    }

    /** Removes a previously added [listener]. */
    fun removeListener(listener: (id: Int) -> Unit) {
        listeners.remove(element = listener)
    }

    /** Marks component [id] as composed in this tree. */
    fun componentComposed(id: Int) {
        composedCounts[id] = (composedCounts[id] ?: 0) + 1
    }

    /** Marks component [id] as no longer composed, clearing its size when no copies remain. */
    fun componentGone(id: Int) {
        val count = composedCounts[id] ?: return
        if (count <= 1) {
            composedCounts.remove(key = id)
            sizes.remove(key = id)
        } else {
            composedCounts[id] = count - 1
        }
    }

    /** Returns whether component [id] is currently composed in this tree. */
    fun isComposed(id: Int): Boolean = (composedCounts[id] ?: 0) > 0

    /** Returns the latest measured pixel size of component [id], or null if none. */
    fun sizeOf(id: Int): IntSize? = sizes[id]

    /** Returns the live slot spaces of component [componentId], preferring spaces matching [isDocumentSpace]. */
    fun spacesOf(
        componentId: Int,
        isDocumentSpace: (slot: String, space: Constraints) -> Boolean,
    ): Map<String, Constraints> = slotSpaces.spacesOf(componentId = componentId, isDocumentSpace = isDocumentSpace)

    /** Records that component [id] measured [size] in pixels and notifies listeners. */
    fun componentMeasured(id: Int, size: IntSize) {
        sizes[id] = size
        notifyChanged(id = id)
    }

    override fun slotMeasured(copy: SlotCopy, constraints: Constraints) {
        slotSpaces.measured(copy = copy, constraints = constraints)
        notifyChanged(id = copy.componentId)
    }

    override fun slotGone(copy: SlotCopy) {
        if (!slotSpaces.gone(copy = copy)) return
        notifyChanged(id = copy.componentId)
    }

    private fun notifyChanged(id: Int) {
        listeners.forEach { listener -> listener(id) }
    }
}
