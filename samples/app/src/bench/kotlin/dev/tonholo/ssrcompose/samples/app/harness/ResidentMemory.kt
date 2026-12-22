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

internal fun readingErrorKilobytes(counted: Long, exact: Long): Long = abs(counted - exact)

private fun kilobytesOf(lines: Sequence<String>, key: String): Sequence<Long> = lines
    .filter { it.startsWith(prefix = key) }
    .mapNotNull { it.removePrefix(prefix = key).trim().substringBefore(delimiter = ' ').toLongOrNull() }

/** The most resident memory this process has held since it started, as the kernel counts it. */
internal fun processHighWaterKilobytes(): Long =
    checkNotNull(highWaterKilobytes(status = File(STATUS_PATH).readText())) {
        "No $HIGH_WATER_KEY in the process status"
    }

/** How far the resident memory the kernel counts is from the sum it takes page by page, right now. */
internal fun processReadingErrorKilobytes(): Long {
    val counted = checkNotNull(residentKilobytes(status = File(STATUS_PATH).readText())) {
        "No $RESIDENT_KEY in the process status"
    }
    val exact = checkNotNull(File(SMAPS_PATH).useLines(block = ::mappedResidentKilobytes)) {
        "No $MAPPED_RESIDENT_KEY in the process maps"
    }
    return readingErrorKilobytes(counted = counted, exact = exact)
}
