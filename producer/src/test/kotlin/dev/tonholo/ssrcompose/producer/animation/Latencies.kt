package dev.tonholo.ssrcompose.producer.animation

import kotlin.math.ceil
import kotlin.time.Duration

private const val MEDIAN = 0.5
private const val HIGH = 0.95

/** The median, the 95th percentile and the maximum of some waits, each by the nearest rank. */
internal data class Latencies(val median: Duration, val high: Duration, val max: Duration, val count: Int) {
    override fun toString(): String =
        "${median.inWholeMilliseconds}/${high.inWholeMilliseconds}/${max.inWholeMilliseconds} ($count)"
}

internal fun List<Duration>.latencies(): Latencies =
    Latencies(median = percentile(MEDIAN), high = percentile(HIGH), max = max(), count = size)

/** The wait that [share] of these do not exceed, by the nearest rank. */
internal fun List<Duration>.percentile(share: Double): Duration {
    val sorted = sorted()
    return sorted[ceil(share * sorted.size).toInt().coerceAtLeast(1) - 1]
}
