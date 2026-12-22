package dev.tonholo.ssrcompose.samples.app.harness

import java.io.File
import kotlin.math.abs

private const val HIGH_WATER_KEY = "VmHWM:"
private const val RESIDENT_KEY = "VmRSS:"
private const val MAPPED_RESIDENT_KEY = "Rss:"
private const val STATUS_PATH = "/proc/self/status"
private const val SMAPS_PATH = "/proc/self/smaps"

/** The `VmHWM` of a process status text in kilobytes, or null when the text has none. */
internal fun highWaterKilobytes(status: String): Long? =
    kilobytesOf(lines = status.lineSequence(), key = HIGH_WATER_KEY).firstOrNull()

internal fun residentKilobytes(status: String): Long? =
    kilobytesOf(lines = status.lineSequence(), key = RESIDENT_KEY).firstOrNull()

internal fun mappedResidentKilobytes(lines: Sequence<String>): Long? =
    kilobytesOf(lines = lines, key = MAPPED_RESIDENT_KEY).reduceOrNull(Long::plus)

internal fun readGapKilobytes(counted: Long, mapped: Long): Long = abs(counted - mapped)

private fun kilobytesOf(lines: Sequence<String>, key: String): Sequence<Long> = lines
    .filter { it.startsWith(prefix = key) }
    .mapNotNull { it.removePrefix(prefix = key).trim().substringBefore(delimiter = ' ').toLongOrNull() }

/** The most resident memory this process has held since it started, as the kernel counts it. */
internal fun processHighWaterKilobytes(): Long =
    checkNotNull(highWaterKilobytes(status = File(STATUS_PATH).readText())) {
        "No $HIGH_WATER_KEY in the process status"
    }

/** The distance between the kernel's resident count and the sum over the mappings, which is read a moment later. */
internal fun processReadGapKilobytes(): Long {
    val counted = checkNotNull(residentKilobytes(status = File(STATUS_PATH).readText())) {
        "No $RESIDENT_KEY in the process status"
    }
    val mapped = checkNotNull(File(SMAPS_PATH).useLines(block = ::mappedResidentKilobytes)) {
        "No $MAPPED_RESIDENT_KEY in the process maps"
    }
    return readGapKilobytes(counted = counted, mapped = mapped)
}
