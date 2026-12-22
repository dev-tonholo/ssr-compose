package dev.tonholo.ssrcompose.samples.server

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update

/** The bytes that wait in one direction, at most [limit]. A frame larger than [limit] may wait alone. */
internal class WaitingBytes(private val limit: Long) {
    private val waiting = MutableStateFlow<Long?>(value = 0L)

    suspend fun take(size: Int) {
        do {
            val current = waiting.first { it == null || it == 0L || it + size <= limit }
        } while (!waiting.compareAndSet(expect = current, update = current?.plus(size)))
    }

    fun giveBack(size: Int) {
        waiting.update { it?.minus(size) }
    }

    /** Stops counting, so that no [take] waits any more. */
    fun lift() {
        waiting.value = null
    }
}
