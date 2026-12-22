package dev.tonholo.ssrcompose.samples.app.harness

/** How to read each memory figure that [peakMemory] follows, in kilobytes. */
internal class MemoryReaders(
    val resident: () -> Long,
    val heap: () -> Long = ::usedHeapKilobytes,
    val native: () -> Long = ::usedNativeHeapKilobytes,
)
