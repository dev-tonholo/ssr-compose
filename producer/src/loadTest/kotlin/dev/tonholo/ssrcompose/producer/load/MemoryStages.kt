package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.producer.memory.ProcessMemory
import dev.tonholo.ssrcompose.producer.memory.ScreenCost

/** The share of the heap that live data may fill. */
internal const val HEAP_FILL_PERCENT = 85
private const val PERCENT = 100
private const val KB_PER_MB = 1024L
private const val TARGET_SESSIONS = 10_000L

/** The memory readings of one run: the base, then one after each stage. */
internal class MemoryStages(private val readMemory: () -> ProcessMemory = ProcessMemory::settled) {
    private var base: ProcessMemory? = null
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
        val last = checkNotNull(stages.lastOrNull()) { "No stage was read" }
        val first = stages.first().takeIf { stages.size > 1 } ?: Stage(sessions = 0, memory = baseReading())
        return ScreenCost.between(base = first.memory, live = last.memory, screens = last.sessions - first.sessions)
    }

    /** The memory in use that one session added since the base, one-off costs included. */
    fun inUsePerSessionKb(): Long {
        val last = checkNotNull(stages.lastOrNull()) { "No stage was read" }
        return (last.memory.inUseKb - baseReading().inUseKb) / last.sessions
    }

    /**
     * How many sessions fit in what the host had free at the base reading, plus what the process held then, less
     * [reserveKb]. Null when the slope gives a session no cost.
     */
    fun projection(hostAvailableKb: Long, reserveKb: Long): Projection? {
        val base = baseReading()
        val slope = slope()
        val sessionKb = withHeadroom(heapKb = slope.heapKb) + slope.nativeKb
        if (sessionKb <= 0) return null
        val baseNativeKb = base.residentKb - base.heapCommittedKb
        val forSessionsKb = hostAvailableKb + base.residentKb - reserveKb - baseNativeKb
        val sessionsFit = forSessionsKb.coerceAtLeast(minimumValue = 0) / sessionKb
        val heapSessions = sessionsFit.coerceAtMost(maximumValue = TARGET_SESSIONS)
        val heapKb = withHeadroom(heapKb = base.heapUsedKb + heapSessions * slope.heapKb)
        return Projection(
            sessionsFit = sessionsFit,
            heapSessions = heapSessions,
            heapMb = (heapKb + KB_PER_MB - 1) / KB_PER_MB,
        )
    }

    private fun baseReading(): ProcessMemory = checkNotNull(base) { "The base was not read" }

    private fun withHeadroom(heapKb: Long): Long = heapKb * PERCENT / HEAP_FILL_PERCENT

    private data class Stage(val sessions: Int, val memory: ProcessMemory)
}
