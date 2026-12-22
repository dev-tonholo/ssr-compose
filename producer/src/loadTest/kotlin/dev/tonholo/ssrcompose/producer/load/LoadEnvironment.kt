package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.producer.memory.allocatorVariables
import java.io.File
import java.lang.management.ManagementFactory

private const val GOVERNOR_FILE = "/sys/devices/system/cpu/cpu0/cpufreq/scaling_governor"
private const val BUSY_LOAD_AVERAGE = 1.0
private const val SYSTEM_PROPERTY = "-D"

internal const val NOT_IDLE = "machine not idle, times not valid"

/** A [loadAverage] below 0 is one that cannot be read, so the machine is not known to be idle. */
internal fun isIdle(loadAverage: Double): Boolean = loadAverage in 0.0..BUSY_LOAD_AVERAGE

/** The lines that say what machine a run is on. System properties are left out, for they hold paths and addresses. */
internal fun environmentLines(availableKb: Long?, swappedKb: Long?, loadAverage: Double): List<String> {
    val runtime = ManagementFactory.getRuntimeMXBean()
    val flags = runtime.inputArguments.filterNot { it.startsWith(SYSTEM_PROPERTY) }
    val allocator = allocatorVariables.joinToString { name -> "$name=${System.getenv(name) ?: "unset"}" }
    val governor = File(GOVERNOR_FILE).takeIf { it.exists() }?.readText()?.trim() ?: "unknown"
    return listOfNotNull(
        "java ${System.getProperty("java.version")}, processors ${Runtime.getRuntime().availableProcessors()}, " +
            "governor $governor, load average ${loadAverage.takeIf { it >= 0 } ?: "unknown"}",
        "jvm flags: $flags",
        "allocator: $allocator",
        "available ${availableKb.orUnknown()} KB, swap in use by this process ${swappedKb.orUnknown()} KB",
        NOT_IDLE.takeUnless { isIdle(loadAverage = loadAverage) },
    )
}

internal fun Long?.orUnknown(): String = this?.toString() ?: "unknown"
