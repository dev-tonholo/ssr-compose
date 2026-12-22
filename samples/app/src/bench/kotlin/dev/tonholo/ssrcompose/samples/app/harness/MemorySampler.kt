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
 * Runs [block] while reading the used Java and native heaps and the resident memory every [interval] and returns the
 * highest reading of each. The native heap and the resident memory are read once more when [block] ends. The sampler
 * has stopped, and its last read is in the result, when this returns.
 */
internal suspend fun peakMemory(
    interval: Duration,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
    readers: MemoryReaders,
    block: suspend () -> Unit,
): MemoryPeaks = coroutineScope {
    var heapPeak = 0L
    var nativePeak = 0L
    var residentPeak = 0L
    val sampler = launch(dispatcher) {
        while (isActive) {
            heapPeak = maxOf(heapPeak, readers.heap())
            nativePeak = maxOf(nativePeak, readers.native())
            residentPeak = maxOf(residentPeak, readers.resident())
            delay(interval)
        }
    }
    try {
        block()
    } finally {
        sampler.cancelAndJoin()
    }
    MemoryPeaks(
        heapKilobytes = heapPeak,
        nativeKilobytes = maxOf(nativePeak, readers.native()),
        residentKilobytes = maxOf(residentPeak, readers.resident()),
    )
}
