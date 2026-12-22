package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.producer.memory.HostGuard
import dev.tonholo.ssrcompose.producer.memory.ProcessMemory
import java.lang.management.ManagementFactory

private const val BYTES_PER_KB = 1024L

/** What a run asks of the machine it is on. */
internal data class Host(
    val mayOpenAfter: (held: Int) -> Boolean,
    val availableKb: () -> Long?,
    val swappedKb: () -> Long?,
    val residentKb: () -> Long,
    val heapMaxKb: Long,
    /** The load average of the machine, below 0 where it cannot be read. */
    val loadAverage: () -> Double,
) {
    companion object {
        fun of(guard: HostGuard): Host = Host(
            mayOpenAfter = guard::mayOpenAfter,
            availableKb = ProcessMemory::hostAvailableKb,
            swappedKb = ProcessMemory::swappedKb,
            residentKb = ProcessMemory::residentKb,
            heapMaxKb = Runtime.getRuntime().maxMemory() / BYTES_PER_KB,
            loadAverage = { ManagementFactory.getOperatingSystemMXBean().systemLoadAverage },
        )
    }
}
