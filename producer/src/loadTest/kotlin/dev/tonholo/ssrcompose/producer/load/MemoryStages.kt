package dev.tonholo.ssrcompose.producer.load

import com.sun.management.HotSpotDiagnosticMXBean
import dev.tonholo.ssrcompose.producer.memory.ProcessMemory
import dev.tonholo.ssrcompose.producer.memory.ScreenCost
import java.lang.management.ManagementFactory

/** The share of the heap that live data may fill. */
internal const val HEAP_FILL_PERCENT = 85
private const val PERCENT = 100
private const val KB_PER_MB = 1024L
private const val TARGET_SESSIONS = 10_000L
private const val TOUCH_HEAP_OPTION = "AlwaysPreTouch"

/**
 * The memory readings of one run: the base, then one after each stage. [isHeapTouched] says whether the JVM took its
 * whole heap from the system at the start.
 */
internal class MemoryStages(
    private val readMemory: () -> ProcessMemory = ProcessMemory::settled,
    private val isHeapTouched: Boolean = isJvmOptionOn(name = TOUCH_HEAP_OPTION),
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

    /** The memory in use that one session added since the base, one-off costs included. */
    fun inUsePerSessionKb(): Long {
        val last = checkNotNull(stages.lastOrNull()) { "No stage was read" }
        return (last.memory.inUseKb - baseReading().inUseKb) / last.sessions
    }

    /**
     * How many sessions fit in what the host had free at the base reading, plus what the process held then, less
     * [reserveKb]. What does not grow with the sessions is taken from the last stage, so the one-off costs of the
     * first sessions count. Null when the readings do not grow with the sessions, or when the heap is not fixed and
     * touched up front, because heap pages would then count as native memory.
     */
    fun projection(hostAvailableKb: Long, reserveKb: Long): Projection? {
        val slope = slope()
        val isGrowing = slope.heapKb >= 0 && slope.nativeKb >= 0 && slope.totalKb > 0
        if (!isGrowing || !isHeapFixedAndTouched()) return null
        val last = lastStage()
        val fixedHeapKb = last.memory.heapUsedKb - last.sessions * slope.heapKb
        val fixedNativeKb = last.memory.residentKb - last.memory.heapCommittedKb - last.sessions * slope.nativeKb
        val budgetKb = hostAvailableKb + baseReading().residentKb - reserveKb
        val forSessionsKb = budgetKb - withHeadroom(heapKb = fixedHeapKb) - fixedNativeKb
        val sessionKb = withHeadroom(heapKb = slope.heapKb) + slope.nativeKb
        val sessionsFit = forSessionsKb.coerceAtLeast(minimumValue = 0) / sessionKb
        val heapSessions = sessionsFit.coerceAtMost(maximumValue = TARGET_SESSIONS)
        val heapKb = withHeadroom(heapKb = fixedHeapKb + heapSessions * slope.heapKb)
        return Projection(
            sessionsFit = sessionsFit,
            heapSessions = heapSessions,
            heapMb = (heapKb + KB_PER_MB - 1) / KB_PER_MB,
        )
    }

    private fun isHeapFixedAndTouched(): Boolean {
        val heapKb = baseReading().heapCommittedKb
        return isHeapTouched && stages.all { it.memory.heapCommittedKb == heapKb }
    }

    private fun lastStage(): Stage = checkNotNull(stages.lastOrNull()) { "No stage was read" }

    private fun baseReading(): ProcessMemory = checkNotNull(base) { "The base was not read" }

    private fun withHeadroom(heapKb: Long): Long = heapKb * PERCENT / HEAP_FILL_PERCENT

    private data class Stage(val sessions: Int, val memory: ProcessMemory)
}

private fun isJvmOptionOn(name: String): Boolean =
    ManagementFactory.getPlatformMXBean(HotSpotDiagnosticMXBean::class.java).getVMOption(name).value.toBoolean()
