package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.producer.memory.ProcessMemory
import dev.tonholo.ssrcompose.producer.memory.ScreenCost

/** The share of the heap that live data may fill. */
internal const val HEAP_FILL_PERCENT = 85

/** The memory readings of one run: the base, then one after each stage. */
internal class MemoryStages(
    private val readMemory: () -> ProcessMemory = ProcessMemory::settled,
) {
    /** The reading before any session, or null before it is taken. */
    var base: ProcessMemory? = null
        private set
    private val stages = mutableListOf<Stage>()

    /** The last stage's reading, or null before the first stage. */
    val latest: ProcessMemory? get() = stages.lastOrNull()?.memory

    val count: Int get() = stages.size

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
