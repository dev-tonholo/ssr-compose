package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf

/**
 * The [ScrollIndex] of each scroll of a shown screen, one state each. It is one instance for the life of the screen, so
 * a new document does not change what draws it, and a scroll that reads its index runs again only when that index does.
 */
@Stable
internal class ScrollIndexes {
    private val byId = HashMap<Int, MutableState<ScrollIndex?>>()

    /** The index of the scroll [id], read in composition, or null when it has none. */
    operator fun get(id: Int): ScrollIndex? = stateOf(id = id).value

    /** Sets the index of each scroll to the one in [indexes], and drops those of scrolls it no longer has. */
    fun update(indexes: Map<Int, ScrollIndex>) {
        for (entry in indexes) {
            stateOf(id = entry.key).value = entry.value
        }
        val states = byId.iterator()
        while (states.hasNext()) {
            val entry = states.next()
            if (entry.key !in indexes) {
                entry.value.value = null
                states.remove()
            }
        }
    }

    private fun stateOf(id: Int): MutableState<ScrollIndex?> = byId.getOrPut(id) { mutableStateOf(null) }
}
