package dev.tonholo.ssrcompose.samples.app.harness

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

private const val EPOCH_MILLIS_FLOOR = 1_000_000_000_000L
private const val NANOS_PER_MILLI = 1_000_000.0

/**
 * The ticks shown in one phase. [latenciesMillis] is null when the time of each was not kept. [longestGapMillis] is
 * the longest time without a new tick, the start and the end of the phase included, and null when no tick was drawn
 * since the app started.
 */
internal data class TickFigures(val shown: Int, val latenciesMillis: List<Double>?, val longestGapMillis: Double?)

private data class TickGaps(val latestChangeNanos: Long, val longestNanos: Long = 0L) {
    fun changedAt(nanos: Long) =
        TickGaps(latestChangeNanos = nanos, longestNanos = maxOf(longestNanos, nanos - latestChangeNanos))
}

/**
 * Remembers when each server tick was first drawn. A tick is a count that is the server wall clock in milliseconds;
 * smaller counts are fixed row numbers and only tell that the screen is on the display. Ticks must be drawn on one
 * thread, one after the other. When not [keepsEach], they are only counted.
 */
internal class TickLatencies(
    private val nanoTime: () -> Long = System::nanoTime,
    private val keepsEach: Boolean = true,
) {
    private val firstDrawNanos = ConcurrentHashMap<Long, Long>()
    private val gaps = MutableStateFlow(value = TickGaps(latestChangeNanos = nanoTime()))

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
        if (count < EPOCH_MILLIS_FLOOR || count == latestTick) return
        if (keepsEach) firstDrawNanos.putIfAbsent(count, nanoTime())
        onChange(tick = count)
    }

    fun latenciesMillis(offset: ClockOffset): List<Double> =
        firstDrawNanos.entries.sortedBy { it.key }.map { [tick, nanos] -> offset.serverMillisAt(nanos = nanos) - tick }

    fun figures(offset: ClockOffset): TickFigures {
        val longestGap = gaps.value.changedAt(nanos = nanoTime()).longestNanos / NANOS_PER_MILLI
        val latencies = if (keepsEach) latenciesMillis(offset = offset) else null
        return TickFigures(
            shown = latencies?.size ?: (counted - countedAtReset),
            latenciesMillis = latencies,
            longestGapMillis = longestGap.takeIf { latestTick != 0L },
        )
    }

    fun reset() {
        firstDrawNanos.clear()
        countedAtReset = counted
        gaps.value = TickGaps(latestChangeNanos = nanoTime())
    }

    private fun onChange(tick: Long) {
        latestTick = tick
        counted++
        gaps.update { it.changedAt(nanos = nanoTime()) }
    }
}
