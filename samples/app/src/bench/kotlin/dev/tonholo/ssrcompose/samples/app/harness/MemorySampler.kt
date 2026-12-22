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
 * Runs [block] while reading the used Java and native heaps every [interval] and returns the highest reading of each.
 * The native heap is read once more when [block] ends. The sampler has stopped, and its last read is in the result,
 * when this returns.
 */
internal suspend fun peakMemory(
    interval: Duration,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
    readHeap: () -> Long = ::usedHeapKilobytes,
    readNative: () -> Long = ::usedNativeHeapKilobytes,
    block: suspend () -> Unit,
): MemoryPeaks = coroutineScope {
    var heapPeak = 0L
    var nativePeak = 0L
    val sampler = launch(dispatcher) {
        while (isActive) {
            heapPeak = maxOf(heapPeak, readHeap())
            nativePeak = maxOf(nativePeak, readNative())
            delay(interval)
        }
    }
    try {
        block()
    } finally {
        sampler.cancelAndJoin()
    }
    MemoryPeaks(heapKilobytes = heapPeak, nativeKilobytes = maxOf(nativePeak, readNative()))
}
