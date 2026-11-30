package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.ui.unit.Constraints
import dev.tonholo.ssrcompose.consumer.internal.document.SlotCopy

private typealias CopySpaces = LinkedHashMap<SlotCopy, Constraints>

/**
 * The spaces of the measured slot copies that are still composed.
 * A slot's space is the document's space when one of them has it, and else that of the copy composed first among them.
 */
internal class LiveSlotSpaces {
    private val byComponent = HashMap<Int, LinkedHashMap<String, CopySpaces>>()

    fun measured(copy: SlotCopy, constraints: Constraints) {
        val slots = byComponent.getOrPut(key = copy.componentId) { LinkedHashMap() }
        slots.getOrPut(key = copy.slot) { CopySpaces() }[copy] = constraints
    }

    /** Forgets [copy]. Returns false when it was never measured. */
    fun gone(copy: SlotCopy): Boolean {
        val slots = byComponent[copy.componentId]
        val copies = slots?.get(key = copy.slot)
        if (slots == null || copies?.remove(key = copy) == null) return false
        if (copies.isEmpty()) slots.remove(key = copy.slot)
        if (slots.isEmpty()) byComponent.remove(key = copy.componentId)
        return true
    }

    fun spacesOf(
        componentId: Int,
        isDocumentSpace: (slot: String, space: Constraints) -> Boolean,
    ): Map<String, Constraints> = byComponent[componentId].orEmpty().mapValues { (slot, copies) ->
        copies.values.firstOrNull { space -> isDocumentSpace(slot, space) } ?: oldestSpaceIn(copies = copies)
    }

    private fun oldestSpaceIn(copies: CopySpaces): Constraints =
        copies.entries.minBy { (copy, _) -> copy.compositionOrder }.value
}
