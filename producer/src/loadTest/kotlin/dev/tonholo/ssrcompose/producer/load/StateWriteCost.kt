package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.producer.animation.percentile
import java.util.Locale
import kotlin.time.Duration
import kotlin.time.DurationUnit

private const val MEDIAN = 0.5

/** What writes of one state cost: for each write in [writes], the wait of every session from it to its frame. */
internal data class StateWriteCost(val writes: List<List<Duration>>) {
    fun summary(): String {
        val sessions = writes.first().size
        val last = medianOf { it.max() }
        val perSession = "%.2f".format(Locale.ROOT, last.milliseconds() / sessions)
        val spent = writes.fold(initial = Duration.ZERO) { sum, waits -> sum + waits.max() }
        val frames = writes.sumOf { it.size } / spent.toDouble(DurationUnit.SECONDS)
        return "state write: ${writes.size} writes to $sessions sessions, " +
            "first session after ${medianOf { it.min() }.text()}, " +
            "half after ${medianOf { it.percentile(share = MEDIAN) }.text()}, last after ${last.text()} (medians), " +
            "$perSession ms for each session, ${"%.0f".format(Locale.ROOT, frames)} frames a second"
    }

    private fun medianOf(time: (List<Duration>) -> Duration): Duration = writes.map(time).percentile(share = MEDIAN)

    private fun Duration.milliseconds(): Double = toDouble(DurationUnit.MILLISECONDS)

    private fun Duration.text(): String = "${"%.1f".format(Locale.ROOT, milliseconds())} ms"
}
