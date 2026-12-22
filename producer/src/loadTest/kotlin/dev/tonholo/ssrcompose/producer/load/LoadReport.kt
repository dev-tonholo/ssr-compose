package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.producer.memory.ProcessMemory

/** Prints the lines of a run, each one as soon as it is known. */
internal class LoadReport(private val print: (String) -> Unit) {
    fun line(text: String) {
        print("LOAD $text")
    }

    fun environment(host: Host) {
        environmentLines(availableKb = host.availableKb(), swappedKb = host.swappedKb()).forEach(::line)
    }

    fun base(memory: ProcessMemory, availableKb: Long?) {
        line(text = "base: $memory, available ${availableKb.orUnknown()} KB")
    }

    fun stage(reading: StageReading) {
        val name = "stage ${reading.number}"
        val swapped = if ((reading.swappedKb ?: 0) > 0) ", swapped, not valid" else ""
        val memory = reading.memory
        line(
            text = "$name: ${reading.sessions} sessions$swapped; resident before collection " +
                "${reading.residentBeforeKb} KB, read in ${reading.took.inWholeMilliseconds} ms",
        )
        line(
            text = "$name: $memory, swap ${reading.swappedKb.orUnknown()} KB, " +
                "available ${reading.availableKb.orUnknown()} KB",
        )
        val oneOff = if (reading.number == 1) "from the base, one-off costs included" else "from stage 1"
        line(text = "$name: per session ${reading.slope} ($oneOff)")
        val inUseKb = memory.heapUsedKb + memory.residentKb - memory.heapCommittedKb
        line(text = "$name: in use after a collection $inUseKb KB, held by the process ${memory.residentKb} KB")
    }

    fun projection(number: Int, projection: Projection, reserveMb: Long) {
        line(
            text = "stage $number: projected, not measured: ${projection.sessionsFit} sessions fit with " +
                "$reserveMb MB kept free; heap for ${projection.heapSessions} sessions: ${projection.heapMb} MB",
        )
    }
}
