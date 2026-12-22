package dev.tonholo.ssrcompose.producer.animation

import dev.tonholo.ssrcompose.producer.internal.scene.sceneDispatcher
import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration
import kotlin.time.measureTime
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable

/** The producer's scene thread, adding up how long the tasks it runs take. */
internal class SceneBusyDispatcher : CoroutineDispatcher() {
    @Volatile
    var busy: Duration = Duration.ZERO
        private set

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        sceneDispatcher.dispatch(context = context, block = Runnable { busy += measureTime { block.run() } })
    }
}
