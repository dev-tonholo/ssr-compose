package dev.tonholo.ssrcompose.samples.app.harness

import android.os.Debug

private const val BYTES_PER_KILOBYTE = 1024L

internal data class GarbageCollections(val count: Long, val blockingCount: Long, val millis: Long) {
    operator fun minus(other: GarbageCollections) = GarbageCollections(
        count = count - other.count,
        blockingCount = blockingCount - other.blockingCount,
        millis = millis - other.millis,
    )

    companion object {
        fun now() = GarbageCollections(
            count = stat(name = "art.gc.gc-count"),
            blockingCount = stat(name = "art.gc.blocking-gc-count"),
            millis = stat(name = "art.gc.gc-time"),
        )

        private fun stat(name: String): Long = Debug.getRuntimeStat(name)?.toLongOrNull() ?: 0L
    }
}

internal fun usedNativeHeapKilobytes(): Long = Debug.getNativeHeapAllocatedSize() / BYTES_PER_KILOBYTE

/** The memory the whole process holds, as the platform counts it. Slow on old phones. */
internal fun processTotalKilobytes(): Long = Debug.MemoryInfo().also(Debug::getMemoryInfo).totalPss.toLong()

internal fun usedHeapKilobytes(): Long {
    val runtime = Runtime.getRuntime()
    return (runtime.totalMemory() - runtime.freeMemory()) / BYTES_PER_KILOBYTE
}
