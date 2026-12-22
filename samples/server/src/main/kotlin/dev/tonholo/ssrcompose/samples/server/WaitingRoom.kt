package dev.tonholo.ssrcompose.samples.server

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update

/** What may wait in one direction: at most [maxFrames] frames of [maxBytes] together. A larger frame may wait alone. */
internal class WaitingRoom(private val maxFrames: Int, private val maxBytes: Long) {
    private val occupied = MutableStateFlow<Occupied?>(value = Occupied(frames = 0, bytes = 0L))

    suspend fun take(size: Int) {
        do {
            val current = occupied.first { it == null || it.hasRoomFor(size = size) }
        } while (!occupied.compareAndSet(expect = current, update = current?.with(size = size)))
    }

    fun giveBack(size: Int) {
        occupied.update { it?.without(size = size) }
    }

    /** Stops counting, so that no [take] waits any more. */
    fun lift() {
        occupied.value = null
    }

    private fun Occupied.hasRoomFor(size: Int) = frames == 0 || (frames < maxFrames && bytes + size <= maxBytes)

    private data class Occupied(val frames: Int, val bytes: Long) {
        fun with(size: Int) = Occupied(frames = frames + 1, bytes = bytes + size)

        fun without(size: Int) = Occupied(frames = frames - 1, bytes = bytes - size)
    }
}
