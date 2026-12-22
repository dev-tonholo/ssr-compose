package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.producer.memory.ProcessMemory

private const val SESSION_MEMORY_BUDGET_KB = 2_867L

/** Prints the lines of a run, each one as soon as it is known. */
internal class LoadReport(private val print: (String) -> Unit) {
    private var areTimesValid = true

    fun line(text: String) {
        print("LOAD $text")
    }

    /** Prints a line with a time, and says so when the machine was not idle at the start of the run. */
    fun time(text: String) {
        line(text = if (areTimesValid) text else "$text; $NOT_IDLE")
    }

    /** Takes the load average at the start of the run, which decides for all its times. */
    fun startedAt(loadAverage: Double) {
        areTimesValid = isIdle(loadAverage = loadAverage)
    }

    fun environment(availableKb: Long?, swappedKb: Long?, loadAverage: Double) {
        environmentLines(availableKb = availableKb, swappedKb = swappedKb, loadAverage = loadAverage).forEach(::line)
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
        line(
            text = "$name: in use after a collection ${memory.inUseKb} KB, " +
                "held by the process ${memory.residentKb} KB",
        )
        line(
            text = "$name: in use after a collection ${reading.inUsePerSessionKb} KB per session with the one-off " +
                "costs, budget $SESSION_MEMORY_BUDGET_KB KB (reported, not checked)",
        )
    }

    fun notChecked(timedScreens: Boolean) {
        val firstScreen = if (timedScreens) "" else "the time to the first screen (SC-005), "
        line(
            text = "not checked by this run: the ten catalog versions (T103), $firstScreen" +
                "the frames sent while idle and the memory budget",
        )
    }

    fun projection(number: Int, projection: Projection, reserveMb: Long) {
        line(
            text = "stage $number: projected, not measured: ${projection.sessionsFit} sessions fit with " +
                "$reserveMb MB kept free; heap for ${projection.heapSessions} sessions: ${projection.heapMb} MB",
        )
    }
}
