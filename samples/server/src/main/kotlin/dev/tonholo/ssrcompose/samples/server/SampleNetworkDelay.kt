package dev.tonholo.ssrcompose.samples.server

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

private const val DELAY_VARIABLE = "SSRCOMPOSE_SAMPLE_DELAY_MS"

internal fun sampleNetworkDelay(environment: (String) -> String?): Duration {
    val value = environment(DELAY_VARIABLE) ?: return Duration.ZERO
    val delay = value.toLongOrNull()?.milliseconds
    require(delay != null && delay >= Duration.ZERO && delay.isFinite()) {
        "$DELAY_VARIABLE must be a whole number of milliseconds, 0 or more, and not endless"
    }
    return delay
}
