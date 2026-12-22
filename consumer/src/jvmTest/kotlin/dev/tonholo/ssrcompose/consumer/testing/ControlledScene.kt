package dev.tonholo.ssrcompose.consumer.testing

import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ImageComposeScene
import dev.tonholo.ssrcompose.consumer.internal.session.SessionTiming
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

private const val MAX_TURNS = 50

/**
 * Runs [block] with [content] in a desktop scene whose composition and main dispatcher run on the test scheduler, so
 * queued work runs only when the test suspends or calls `testScheduler.runCurrent()`. A screen that takes the timing
 * that [content] receives also decodes its messages there, and paces its reports in virtual time.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun runControlledScene(
    density: Float = 1f,
    content: @Composable SessionTiming.() -> Unit,
    block: suspend TestScope.(ImageComposeScene) -> Unit,
) = runTest {
    val dispatcher = StandardTestDispatcher(scheduler = testScheduler)
    val timing = SessionTiming(decodingContext = dispatcher, clock = testScheduler.timeSource)
    Dispatchers.setMain(dispatcher = dispatcher)
    try {
        withDesktopScene(context = dispatcher, density = density) { scene ->
            scene.setContent { timing.content() }
            testScheduler.runCurrent()
            block(scene)
        }
    } finally {
        Dispatchers.resetMain()
    }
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
