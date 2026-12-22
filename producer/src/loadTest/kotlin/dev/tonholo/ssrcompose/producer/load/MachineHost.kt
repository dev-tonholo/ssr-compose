package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.producer.memory.HostGuard
import dev.tonholo.ssrcompose.producer.memory.ProcessMemory
import java.lang.management.ManagementFactory

private const val BYTES_PER_KB = 1024L

/** The machine this process runs on, where [guard] says when it has no room. */
internal class MachineHost(private val guard: HostGuard) : Host {
    override val heapMaxKb: Long = Runtime.getRuntime().maxMemory() / BYTES_PER_KB

    override fun mayOpenAfter(held: Int): Boolean = guard.mayOpenAfter(opened = held)

    override fun availableKb(): Long? = ProcessMemory.hostAvailableKb()

    override fun swappedKb(): Long? = ProcessMemory.swappedKb()

    override fun residentKb(): Long = ProcessMemory.residentKb()

    override fun loadAverage(): Double = ManagementFactory.getOperatingSystemMXBean().systemLoadAverage
}
