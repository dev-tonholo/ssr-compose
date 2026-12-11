package dev.tonholo.ssrcompose.samples.app.harness

import kotlin.time.Duration
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Runs [block] while reading the used heap every [interval] and returns the highest reading.
 * The sampler has stopped, and its last read is in the result, when this returns.
 */
internal suspend fun peakHeapKilobytes(
    interval: Duration,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
    read: () -> Long = ::usedHeapKilobytes,
    block: suspend () -> Unit,
): Long = coroutineScope {
    var peak = 0L
    val sampler = launch(dispatcher) {
        while (isActive) {
            peak = maxOf(peak, read())
            delay(interval)
        }
    }
    try {
        block()
    } finally {
        sampler.cancelAndJoin()
    }
    peak
}
