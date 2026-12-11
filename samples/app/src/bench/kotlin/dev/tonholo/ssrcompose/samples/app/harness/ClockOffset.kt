package dev.tonholo.ssrcompose.samples.app.harness

private const val NANOS_PER_MILLI = 1_000_000.0
private const val MIDPOINT = 2.0

/** One ping to the server: the device clock when it left and came back, and the server clock in the reply. */
internal data class ClockSample(val sentNanos: Long, val receivedNanos: Long, val serverMillis: Long)

/** The gap between the server wall clock and the device monotonic clock. */
internal data class ClockOffset(val millis: Double) {
    fun serverMillisAt(nanos: Long): Double = nanos / NANOS_PER_MILLI + millis
}

/** Takes the ping with the shortest round trip and assumes the server answered halfway through it. */
internal fun estimateClockOffset(samples: List<ClockSample>): ClockOffset {
    require(samples.isNotEmpty()) { "At least one clock ping is needed" }
    val best = samples.minBy { it.receivedNanos - it.sentNanos }
    val middleNanos = (best.sentNanos + best.receivedNanos) / MIDPOINT
    return ClockOffset(millis = best.serverMillis - middleNanos / NANOS_PER_MILLI)
}
