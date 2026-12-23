package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.producer.memory.ProcessMemory
import dev.tonholo.ssrcompose.producer.memory.ScreenCost

/** The memory readings of one run: the base, then one after each stage. */
internal class MemoryStages(
    private val readMemory: () -> ProcessMemory = ProcessMemory::settled,
) {
    private var base: ProcessMemory? = null
    private val stages = mutableListOf<Stage>()

    fun readBase(): ProcessMemory = readMemory().also { base = it }

    fun readStage(sessions: Int): ProcessMemory =
        readMemory().also { stages.add(Stage(sessions = sessions, memory = it)) }

    /**
     * What one session costs, from the first stage to the last, so that the one-off costs of the first sessions stay
     * out. With one stage it runs from the base and holds them.
     */
    fun slope(): ScreenCost {
        val last = lastStage()
        val first = stages.first().takeIf { stages.size > 1 } ?: Stage(sessions = 0, memory = baseReading())
        return ScreenCost.between(base = first.memory, live = last.memory, screens = last.sessions - first.sessions)
    }

    private fun lastStage(): Stage = checkNotNull(stages.lastOrNull()) { "No stage was read" }

    private fun baseReading(): ProcessMemory = checkNotNull(base) { "The base was not read" }

    private data class Stage(val sessions: Int, val memory: ProcessMemory)
}
