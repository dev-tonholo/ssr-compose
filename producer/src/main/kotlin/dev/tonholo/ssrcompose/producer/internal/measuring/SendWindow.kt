package dev.tonholo.ssrcompose.producer.internal.measuring

internal const val FRAMES_IN_FLIGHT = 1

/**
 * The frames of one open screen the device has not acknowledged yet. A screen reads and sends only while
 * [hasRoom], and renders without it only for a trigger. Scene thread only.
 *
 * @param framesInFlight how many frames may wait for an acknowledgement.
 */
internal class SendWindow(private val framesInFlight: Int = FRAMES_IN_FLIGHT) {
    private val unacknowledged = ArrayDeque<Long>()

    val hasRoom: Boolean get() = unacknowledged.size < framesInFlight

    fun sent(revision: Long) {
        unacknowledged.addLast(element = revision)
    }

    /** Acknowledges [revision] and every frame sent before it. A revision that is not waiting changes nothing. */
    fun applied(revision: Long) {
        val position = unacknowledged.indexOf(element = revision)
        if (position < 0) return
        repeat(times = position + 1) { unacknowledged.removeFirst() }
    }
}
