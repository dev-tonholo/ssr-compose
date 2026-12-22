package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.producer.memory.ProcessMemory

/** Stages that answer with [readings] in order and collect no garbage. */
internal fun stagesReading(vararg readings: ProcessMemory): MemoryStages {
    val next = readings.iterator()
    return MemoryStages(readMemory = next::next)
}

internal fun memory(heapUsedKb: Long, residentKb: Long = heapUsedKb, heapCommittedKb: Long = heapUsedKb) =
    ProcessMemory(
        heapUsedKb = heapUsedKb,
        heapCommittedKb = heapCommittedKb,
        residentKb = residentKb,
        jvmCommittedKb = null,
    )
