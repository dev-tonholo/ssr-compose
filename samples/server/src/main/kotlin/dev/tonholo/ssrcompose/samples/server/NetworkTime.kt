package dev.tonholo.ssrcompose.samples.server

import kotlin.time.Duration
import kotlin.time.TimeSource
import kotlinx.coroutines.delay

/** How a late network reads the time and waits for it to pass. */
internal class NetworkTime(
    val clock: TimeSource.WithComparableMarks = TimeSource.Monotonic,
    val wait: suspend (Duration) -> Unit = { delay(duration = it) },
)
