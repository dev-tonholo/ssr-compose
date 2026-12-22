package dev.tonholo.ssrcompose.samples.app.harness

import java.io.File

private const val HIGH_WATER_KEY = "VmHWM:"

/** The `VmHWM` of a process status text in kilobytes, or null when the text has none. */
internal fun highWaterKilobytes(status: String): Long? = status.lineSequence()
    .firstOrNull { it.startsWith(prefix = HIGH_WATER_KEY) }
    ?.removePrefix(prefix = HIGH_WATER_KEY)
    ?.trim()
    ?.substringBefore(delimiter = ' ')
    ?.toLongOrNull()

/** The most resident memory this process has held since it started, as the kernel counts it. */
internal fun processHighWaterKilobytes(): Long =
    checkNotNull(highWaterKilobytes(status = File("/proc/self/status").readText())) {
        "No $HIGH_WATER_KEY in the process status"
    }
