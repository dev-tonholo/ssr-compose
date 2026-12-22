package dev.tonholo.ssrcompose.consumer.testing

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ImageComposeScene
import dev.tonholo.ssrcompose.consumer.internal.session.SessionTiming
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext

private const val MAX_TURNS = 50

/**
 * Runs [block] with [content] in a desktop scene whose composition and main dispatcher run on the test scheduler, so
 * queued work runs only when the test suspends or calls `testScheduler.runCurrent()`. A screen that takes the timing
 * that [content] receives also decodes its messages there, and paces its reports in virtual time.
 * The dispatcher posts, as Android's main thread does, unless it [resumesAtOnce].
 * The main dispatcher is reset only after all work of the scene has finished, also when the test is cancelled.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun runControlledScene(
    density: Float = 1f,
    resumesAtOnce: Boolean = false,
    content: @Composable SessionTiming.() -> Unit,
    block: suspend TestScope.(ImageComposeScene) -> Unit,
) = runTest {
    val dispatcher = when {
        resumesAtOnce -> UnconfinedTestDispatcher(scheduler = testScheduler)
        else -> StandardTestDispatcher(scheduler = testScheduler)
    }
    val timing = SessionTiming(decodingContext = dispatcher, clock = testScheduler.timeSource)
    var sceneJob: Job? = null
    Dispatchers.setMain(dispatcher = dispatcher)
    try {
        withDesktopScene(context = dispatcher, density = density) { scene ->
            scene.setContent {
                ReportRootJobEffect { job -> sceneJob = job }
                timing.content()
            }
            testScheduler.runCurrent()
            block(scene)
        }
    } finally {
        withContext(context = NonCancellable) {
            sceneJob?.cancelAndJoin()
            Dispatchers.resetMain()
        }
    }
}

/** Reports the job that every effect of this composition descends from. */
@OptIn(ExperimentalCoroutinesApi::class)
@Composable
private fun ReportRootJobEffect(report: (Job) -> Unit) {
    val scope = rememberCoroutineScope()
    SideEffect { report(generateSequence(seed = scope.coroutineContext.job) { job -> job.parent }.last()) }
}

/**
 * Draws a frame when [scene] is given and runs the work queued on the test scheduler, again and again, until [done]
 * holds, and tells whether it did. Without a [scene] no frame is drawn, so no layout pass happens. Each turn first
 * sends the pending snapshot changes. The virtual clock does not move.
 */
internal fun TestScope.awaitControlled(scene: ImageComposeScene? = null, done: () -> Boolean): Boolean =
    generateSequence {
        Snapshot.sendApplyNotifications()
        scene?.render()?.close()
        testScheduler.runCurrent()
        done()
    }.take(n = MAX_TURNS).any { finished -> finished }
