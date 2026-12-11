package dev.tonholo.ssrcompose.samples.app.harness

import java.util.concurrent.ConcurrentHashMap

private const val EPOCH_MILLIS_FLOOR = 1_000_000_000_000L

/**
 * Remembers when each server tick was first drawn. A tick is a count that is the server wall clock in milliseconds;
 * smaller counts are fixed row numbers and only tell that the screen is on the display.
 */
internal class TickLatencies(private val nanoTime: () -> Long = System::nanoTime) {
    private val firstDrawNanos = ConcurrentHashMap<Long, Long>()

    @Volatile
    var hasDrawn: Boolean = false
        private set

    fun onDrawn(count: Long) {
        hasDrawn = true
        if (count >= EPOCH_MILLIS_FLOOR) firstDrawNanos.putIfAbsent(count, nanoTime())
    }

    fun latenciesMillis(offset: ClockOffset): List<Double> =
        firstDrawNanos.entries.sortedBy { it.key }.map { (tick, nanos) -> offset.serverMillisAt(nanos = nanos) - tick }

    fun reset() {
        firstDrawNanos.clear()
    }
}
