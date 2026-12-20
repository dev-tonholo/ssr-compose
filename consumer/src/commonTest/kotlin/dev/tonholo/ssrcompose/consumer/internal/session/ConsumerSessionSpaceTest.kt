@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.session

import androidx.compose.runtime.snapshots.Snapshot
import dev.tonholo.ssrcompose.core.document.Viewport
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val NEWER_REASON = "Resting again"
internal val LATE_SPACE = Viewport(width = 300f, height = 500f)

class ConsumerSessionSpaceTest {
    @Test
    fun `given no usable space, when the session starts, then it opens no connection`() = runTest {
        // Arrange
        val harness = Harness(scope = this, space = null)

        // Act
        harness.start()
        runCurrent()

        // Assert
        assertEquals(expected = 0, actual = harness.opened)
    }

    @Test
    fun `given a retry measured and then a late screen applied, when both are queued, then no second open is sent`() =
        runTest {
            // Arrange
            val harness = retryWaitingForItsLayout()

            // Act
            harness.screenSpace.loadingMeasured = true
            Snapshot.sendApplyNotifications()
            harness.offerScreen()
            runCurrent()

            // Assert
            val opens = harness.connection.messagesAfterIntroduction().filterIsInstance<ConsumerMessage.OpenScreen>()
            assertEquals(expected = 1, actual = opens.size)
        }

    @Test
    fun `given a retry waiting for its layout, when a newer problem is retried, then it opens once measured`() =
        runTest {
            // Arrange
            val newerProblems = mapOf(
                "other reason" to (unavailable(UNAVAILABLE_REASON) to unavailable(NEWER_REASON)),
                "same reason" to (unavailable(UNAVAILABLE_REASON) to unavailable(UNAVAILABLE_REASON)),
                "mismatch after unavailable" to (unavailable(UNAVAILABLE_REASON) to Harness::mismatch),
                "same component mismatched twice" to (Harness::mismatch to Harness::mismatch),
            )

            // Act
            val opened = newerProblems.mapValues { (_, problems) ->
                val (first, second) = problems
                val harness = retryWaitingForItsLayout(first = first, retryNewerProblem = true)
                second(harness)
                runCurrent()
                harness.screenSpace.current = LATE_SPACE
                harness.screenSpace.loadingMeasured = true
                Snapshot.sendApplyNotifications()
                runCurrent()
                harness.connection.messagesAfterIntroduction().filterIsInstance<ConsumerMessage.OpenScreen>()
                    .map { open -> open.viewport }
            }

            // Assert
            assertEquals(expected = newerProblems.mapValues { listOf(SPACE, LATE_SPACE) }, actual = opened)
        }

    @Test
    fun `given a retry tapped twice, when a screen arrives before its layout, then the screen stays shown`() = runTest {
        // Arrange
        val harness = retryWaitingForItsLayout()

        // Act
        harness.deliverScreen()
        harness.screenSpace.loadingMeasured = true
        Snapshot.sendApplyNotifications()
        runCurrent()

        // Assert
        assertEquals(expected = 1L, actual = harness.showing().revision)
    }

    @Test
    fun `given a retry taken before a newer answer, when its open ends, then the screen stays shown`() =
        runTest {
            // Arrange
            val harness = acceptedHarness()
            harness.deliverUnavailable()
            val openFinishes = CompletableDeferred<Unit>()
            harness.connection.beforeSend = { openFinishes.await() }
            harness.session.retry()
            runCurrent()
            harness.deliverUnavailable()
            harness.session.retry()
            harness.deliverScreen()

            // Act
            openFinishes.complete(value = Unit)
            runCurrent()

            // Assert
            assertEquals(expected = 1L, actual = harness.showing().revision)
            val opens = harness.connection.messagesAfterIntroduction().filterIsInstance<ConsumerMessage.OpenScreen>()
            assertEquals(expected = 2, actual = opens.size)
        }

    @Test
    fun `given a retry waiting for its layout, when a pending screen arrives, then a new retry is taken up at once`() =
        runTest {
            // Arrange
            val harness = retryWaitingForItsLayout()
            harness.deliverScreen(pending = true)

            // Act
            harness.session.retry()
            runCurrent()

            // Assert
            assertEquals(expected = null, actual = harness.session.pendingDocument.value)
        }
}

private fun unavailable(reason: String): Harness.() -> Unit = {
    connection.deliver(message = ProducerMessage.ScreenUnavailable(screen = SCREEN, reason = reason))
}

private fun Harness.mismatch() {
    deliverScreen()
    session.reportMismatch(revision = showing().revision, component = COMPONENT)
}

/**
 * Taps retry twice for the [first] problem. With [retryNewerProblem], a collector that runs unconfined, so at the
 * moment the next problem is published, also taps once the retry has begun and a problem is published after it.
 */
private fun TestScope.retryWaitingForItsLayout(
    first: Harness.() -> Unit = unavailable(UNAVAILABLE_REASON),
    retryNewerProblem: Boolean = false,
): Harness {
    val harness = Harness(scope = this)
    harness.start(dispatcher = StandardTestDispatcher(scheduler = testScheduler))
    runCurrent()
    harness.accept()
    harness.first()
    runCurrent()
    harness.screenSpace.measuresAtOnce = false
    if (retryNewerProblem) {
        backgroundScope.launch(context = Dispatchers.Unconfined) {
            harness.session.state.dropWhile { state -> state !is SessionState.Connecting }
                .first { state -> state is SessionState.Problem }
            harness.session.retry()
        }
    }
    harness.session.retry()
    harness.session.retry()
    runCurrent()
    return harness
}
