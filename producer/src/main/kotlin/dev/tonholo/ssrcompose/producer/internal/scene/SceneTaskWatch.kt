package dev.tonholo.ssrcompose.producer.internal.scene

import dev.tonholo.ssrcompose.producer.ProducerEvent
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.ThreadContextElement
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Reports each task of one screen that holds the scene thread longer than [limit], once, while it still holds it. It
 * cannot take the thread back. Give the same instance to every context the screen's coroutines run with. The first
 * thread it runs on is the scene thread, so work a screen moves to another dispatcher is not watched.
 *
 * @param scope waits for [limit] on its own dispatcher, which must not be the scene dispatcher.
 */
internal class SceneTaskWatch(
    private val screen: String,
    private val limit: Duration,
    private val scope: CoroutineScope,
    private val clock: TimeSource,
    private val report: (ProducerEvent.SceneThreadHeld) -> Unit,
) : AbstractCoroutineContextElement(key = Key), ThreadContextElement<Boolean> {
    @Volatile
    private var sceneThread: Thread? = null
    private var depth = 0
    private var waiting: Job? = null

    override fun updateThreadContext(context: CoroutineContext): Boolean {
        val thread = Thread.currentThread()
        val scene = sceneThread ?: thread.also { sceneThread = it }
        if (thread !== scene) return false
        if (depth++ == 0) waiting = reportAfterLimit()
        return true
    }

    override fun restoreThreadContext(context: CoroutineContext, oldState: Boolean) {
        if (!oldState) return
        if (--depth == 0) waiting?.cancel()
    }

    private fun reportAfterLimit(): Job {
        val started = clock.markNow()
        return scope.launch(start = CoroutineStart.UNDISPATCHED) {
            delay(duration = limit)
            report(ProducerEvent.SceneThreadHeld(screen = screen, heldFor = started.elapsedNow()))
        }
    }

    companion object Key : CoroutineContext.Key<SceneTaskWatch>
}
