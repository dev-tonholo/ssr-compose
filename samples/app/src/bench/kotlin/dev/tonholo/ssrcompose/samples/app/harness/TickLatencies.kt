package dev.tonholo.ssrcompose.samples.app.harness

import java.util.concurrent.ConcurrentHashMap

private const val EPOCH_MILLIS_FLOOR = 1_000_000_000_000L

/** The ticks shown in one phase. [latenciesMillis] is null when the time of each was not kept. */
internal data class TickFigures(val shown: Int, val latenciesMillis: List<Double>?)

/**
 * Remembers when each server tick was first drawn. A tick is a count that is the server wall clock in milliseconds;
 * smaller counts are fixed row numbers and only tell that the screen is on the display. When not [keepsEach], ticks
 * are only counted. They must then be drawn on one thread, in rising order.
 */
internal class TickLatencies(
    private val nanoTime: () -> Long = System::nanoTime,
    private val keepsEach: Boolean = true,
) {
    private val firstDrawNanos = ConcurrentHashMap<Long, Long>()

    @Volatile
    private var latestTick = 0L

    @Volatile
    private var counted = 0

    @Volatile
    private var countedAtReset = 0

    @Volatile
    var hasDrawn: Boolean = false
        private set

    val keptCount: Int get() = firstDrawNanos.size

    fun onDrawn(count: Long) {
        hasDrawn = true
        if (count < EPOCH_MILLIS_FLOOR) return
        if (keepsEach) firstDrawNanos.putIfAbsent(count, nanoTime()) else countOnce(tick = count)
    }

    fun latenciesMillis(offset: ClockOffset): List<Double> =
        firstDrawNanos.entries.sortedBy { it.key }.map { [tick, nanos] -> offset.serverMillisAt(nanos = nanos) - tick }

    fun figures(offset: ClockOffset): TickFigures {
        if (!keepsEach) return TickFigures(shown = counted - countedAtReset, latenciesMillis = null)
        val latencies = latenciesMillis(offset = offset)
        return TickFigures(shown = latencies.size, latenciesMillis = latencies)
    }

    fun reset() {
        firstDrawNanos.clear()
        countedAtReset = counted
    }

    private fun countOnce(tick: Long) {
        if (tick <= latestTick) return
        latestTick = tick
        counted++
    }
}
