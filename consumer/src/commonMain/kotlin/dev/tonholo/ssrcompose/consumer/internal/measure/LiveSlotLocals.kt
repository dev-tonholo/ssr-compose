package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.runtime.CompositionLocalContext
import androidx.compose.runtime.mutableStateMapOf
import dev.tonholo.ssrcompose.consumer.internal.document.SlotCopy

/** Stores the current locals for each live slot copy. */
internal class LiveSlotLocals {
    private val contexts = mutableStateMapOf<SlotCopy, CompositionLocalContext>()

    operator fun get(copy: SlotCopy): CompositionLocalContext? = contexts[copy]

    fun record(copy: SlotCopy, context: CompositionLocalContext) {
        contexts[copy] = context
    }

    fun gone(copy: SlotCopy) {
        contexts.remove(key = copy)
    }
}
