package dev.tonholo.ssrcompose.producer.internal

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.updateAndGet

/**
 * Numbers the documents a session sends, from 1, rising by one with each. Share one across a session's screens.
 */
internal class Revisions {
    private val last = MutableStateFlow(0L)

    fun next(): Long = last.updateAndGet { it + 1 }
}
