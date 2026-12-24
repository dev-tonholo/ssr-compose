package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.producer.animation.percentile
import java.util.Locale
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit

private const val MEDIAN = 0.5
private const val HIGH = 0.95
private const val HIGHEST = 0.99
private val firstScreenLimit = 1.seconds

/**
 * What sessions that arrived at [rate] a second measured: the wait of each one from its planned time to its first
 * screen, and the [span] from the first planned time to the last of those screens.
 */
internal data class Arrivals(val rate: Int, val waits: List<Duration>, val span: Duration) {
    fun summary(): String {
        val late = waits.count { it >= firstScreenLimit }
        val perSecond = "%.1f".format(Locale.ROOT, waits.size / span.toDouble(DurationUnit.SECONDS))
        val verdict = if (late == 0) "met" else "not met"
        return "arrivals: ${waits.size} sessions at $rate a second, first screen " +
            "median ${waits.percentile(share = MEDIAN).text()}, 95th ${waits.percentile(share = HIGH).text()}, " +
            "99th ${waits.percentile(share = HIGHEST).text()}, longest ${waits.max().text()}, " +
            "$late not under 1 second, $perSecond screens a second; SC-005 $verdict at this rate (server's share only)"
    }

    private fun Duration.text(): String = "$inWholeMilliseconds ms"
}
