package dev.tonholo.ssrcompose.producer.internal.scene

import dev.tonholo.ssrcompose.producer.ProducerEvent
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.ThreadContextElement
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull

/**
 * Reports each task that holds the scene thread longer than [limit], once, while it still holds it. It cannot take
 * the thread back.
 */
internal class SceneTaskWatch(
    private val limit: Duration,
    private val clock: TimeSource,
    private val report: (ProducerEvent.SceneThreadHeld) -> Unit,
) {
    private val running = MutableStateFlow<SceneTask?>(value = null)

    /**
     * Marks the tasks of [screen]. The first thread the result runs on must be the scene thread, and it ignores every
     * other one. A task inside a task counts as part of the outer one.
     */
    fun marksTasksOf(screen: String): CoroutineContext =
        SceneTaskMarks(screen = screen, running = running, clock = clock)

    /** Call it on any dispatcher but the scene's. It never returns, so cancel it when the session ends. */
    suspend fun reportLongTasks() {
        running.filterNotNull().collect { task ->
            delay(duration = limit - task.started.elapsedNow())
            if (running.value === task) {
                report(ProducerEvent.SceneThreadHeld(screen = task.screen, heldFor = task.started.elapsedNow()))
            }
        }
    }
}

private class SceneTask(val screen: String, val started: TimeMark)

private class SceneTaskMarks(
    private val screen: String,
    private val running: MutableStateFlow<SceneTask?>,
    private val clock: TimeSource,
) : AbstractCoroutineContextElement(key = Key), ThreadContextElement<Boolean> {
    @Volatile
    private var sceneThread: Thread? = null

    override fun updateThreadContext(context: CoroutineContext): Boolean {
        val thread = Thread.currentThread()
        val scene = sceneThread ?: thread.also { sceneThread = it }
        val starts = thread === scene && running.value == null
        if (starts) running.value = SceneTask(screen = screen, started = clock.markNow())
        return starts
    }

    override fun restoreThreadContext(context: CoroutineContext, oldState: Boolean) {
        if (oldState) running.value = null
    }

    companion object Key : CoroutineContext.Key<SceneTaskMarks>
}
