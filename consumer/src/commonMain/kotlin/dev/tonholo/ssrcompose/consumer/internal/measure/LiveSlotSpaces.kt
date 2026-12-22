package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.unit.Constraints
import dev.tonholo.ssrcompose.consumer.internal.document.SlotCopy

private typealias CopySpaces = LinkedHashMap<SlotCopy, Constraints>

/**
 * The spaces of the slot copies that were measured since the last [forget] and are still composed.
 * A slot's space is the document's space when one of them has it, and else that of the copy composed first among them.
 */
internal class LiveSlotSpaces {
    private val selectionChanges = mutableStateMapOf<Int, Any>()
    private val byComponent = HashMap<Int, LinkedHashMap<String, CopySpaces>>()

    fun owns(state: Any): Boolean = state === selectionChanges

    fun measured(copy: SlotCopy, constraints: Constraints) {
        val slots = byComponent.getOrPut(key = copy.componentId) { LinkedHashMap() }
        val copies = slots.getOrPut(key = copy.slot) { CopySpaces() }
        if (copies.put(key = copy, value = constraints) != constraints) selectionChanges[copy.componentId] = Any()
    }

    /** Forgets [copy]. Returns false when it was never measured. */
    fun gone(copy: SlotCopy): Boolean {
        val slots = byComponent[copy.componentId]
        val copies = slots?.get(key = copy.slot)
        if (slots == null || copies?.remove(key = copy) == null) return false
        if (copies.isEmpty()) slots.remove(key = copy.slot)
        if (slots.isEmpty()) {
            byComponent.remove(key = copy.componentId)
            selectionChanges.remove(key = copy.componentId)
        } else {
            selectionChanges[copy.componentId] = Any()
        }
        return true
    }

    /** Drops every space. A copy has one again once it is measured again. */
    fun forget() {
        byComponent.clear()
        selectionChanges.clear()
    }

    fun spacesOf(
        componentId: Int,
        isDocumentSpace: (slot: String, space: Constraints) -> Boolean,
    ): Map<String, Constraints> = byComponent[componentId].orEmpty().mapValues { [slot, copies] ->
        selectCopy(copies = copies) { space -> isDocumentSpace(slot, space) }.value
    }

    fun copyOf(componentId: Int, slot: String, matches: (Constraints) -> Boolean) =
        selectionChanges[componentId]?.let { byComponent[componentId]?.get(key = slot) }
            ?.let { selectCopy(copies = it, matches = matches).key }

    private fun selectCopy(copies: CopySpaces, matches: (Constraints) -> Boolean) =
        copies.entries.firstOrNull { [_, space] -> matches(space) }
            ?: copies.entries.minBy { [copy, _] -> copy.compositionOrder }
}
