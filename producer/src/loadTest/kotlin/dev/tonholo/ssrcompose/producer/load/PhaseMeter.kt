package dev.tonholo.ssrcompose.producer.load

import com.sun.management.OperatingSystemMXBean
import dev.tonholo.ssrcompose.producer.internal.scene.SCENE_THREAD_NAME
import java.lang.management.ManagementFactory
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.TimeSource

internal data class Metered<T>(val value: T, val cost: PhaseCost)

/** Measures what a phase of a run takes. The scene thread is the one called [sceneThread]. */
internal class PhaseMeter(
    private val clientTime: ClientTime = ClientTime(),
    private val loadAverage: () -> Double,
    private val sceneThread: String = SCENE_THREAD_NAME,
) {
    private val threads = ManagementFactory.getThreadMXBean()

    suspend fun <T> metered(block: suspend () -> T): Metered<T> {
        val before = Reading.now(meter = this)
        val started = TimeSource.Monotonic.markNow()
        val value = block()
        val wall = started.elapsedNow()
        val after = Reading.now(meter = this)
        val cost = PhaseCost(
            wall = wall,
            sceneThread = after.sceneThread?.minus(other = before.sceneThread ?: Duration.ZERO),
            process = before.process?.let { after.process?.minus(other = it) },
            collection = after.collection - before.collection,
            clients = after.clients - before.clients,
            loadAverage = loadAverage(),
        )
        return Metered(value = value, cost = cost)
    }

    /** A coroutine may add its own name to the thread it runs on, after " @". */
    private fun sceneThreadTime(): Duration? = threads.getThreadInfo(threads.allThreadIds)
        .filterNotNull()
        .filter { it.threadName == sceneThread || it.threadName.startsWith("$sceneThread @") }
        .map { threads.getThreadCpuTime(it.threadId) }
        .filter { it >= 0 }
        .takeIf { it.isNotEmpty() }
        ?.sum()
        ?.nanoseconds

    private fun processTime(): Duration? {
        val system = ManagementFactory.getOperatingSystemMXBean() as? OperatingSystemMXBean
        return system?.processCpuTime?.takeIf { it >= 0 }?.nanoseconds
    }

    private fun collectionTime(): Duration = ManagementFactory.getGarbageCollectorMXBeans()
        .sumOf { it.collectionTime.coerceAtLeast(minimumValue = 0) }
        .milliseconds

    private data class Reading(
        val sceneThread: Duration?,
        val process: Duration?,
        val collection: Duration,
        val clients: Duration,
    ) {
        companion object {
            fun now(meter: PhaseMeter): Reading = Reading(
                sceneThread = meter.sceneThreadTime(),
                process = meter.processTime(),
                collection = meter.collectionTime(),
                clients = meter.clientTime.spent,
            )
        }
    }
}
