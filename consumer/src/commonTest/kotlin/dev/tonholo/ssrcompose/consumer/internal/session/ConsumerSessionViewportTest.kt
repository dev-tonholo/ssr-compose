@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.core.document.Viewport
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val QUIET_MS = 150L
private const val SHOWN_REVISION = 1L
private val RETRY_ROOM = Viewport(width = 300f, height = 500f)
private val LATER_ROOM = Viewport(width = 300f, height = 200f)

class ConsumerSessionViewportTest {
    @Test
    fun `given a retry, when the room changed, then the open carries it and no viewport follows`() = runTest {
        // Arrange
        val harness = acceptedHarness()
        harness.deliverUnavailable()

        // Act
        harness.changeSpace(space = RETRY_ROOM)
        harness.changeRoom(room = RETRY_ROOM)
        harness.session.retry()
        runCurrent()
        advance(milliseconds = QUIET_MS)
        harness.changeRoom(room = LATER_ROOM)
        advance(milliseconds = QUIET_MS)

        // Assert
        val expected = listOf(
            ConsumerMessage.OpenScreen(screen = SCREEN, viewport = SPACE),
            ConsumerMessage.OpenScreen(screen = SCREEN, viewport = RETRY_ROOM),
            ConsumerMessage.ViewportChanged(viewport = LATER_ROOM),
        )
        assertEquals(expected = expected, actual = harness.connection.messagesAfterIntroduction())
    }

    @Test
    fun `given an open that is slow to leave, when a newer room settles, then it follows the open`() = runTest {
        // Arrange
        val harness = acceptedHarness()
        harness.deliverUnavailable()
        val openLeaves = CompletableDeferred<Unit>()
        harness.connection.beforeSend = {
            harness.connection.beforeSend = {}
            openLeaves.await()
        }
        harness.session.retry()
        runCurrent()

        // Act
        harness.changeRoom(room = LATER_ROOM)
        advance(milliseconds = QUIET_MS)
        openLeaves.complete(value = Unit)
        runCurrent()

        // Assert
        val expected = listOf(
            ConsumerMessage.OpenScreen(screen = SCREEN, viewport = SPACE),
            ConsumerMessage.OpenScreen(screen = SCREEN, viewport = SPACE),
            ConsumerMessage.ViewportChanged(viewport = LATER_ROOM),
        )
        assertEquals(expected = expected, actual = harness.connection.messagesAfterIntroduction())
    }

    @Test
    fun `given slow decoding, when a retry follows a settled room, then the old room leaves first`() = runTest {
        // Arrange
        val decoding = HeldDispatcher()
        val harness = Harness(scope = this, decodingContext = decoding)
        harness.start()
        runCurrent()
        harness.accept()
        harness.deliverScreen(revision = SHOWN_REVISION)
        harness.handle(revision = SHOWN_REVISION, shown = true)
        decoding.hold()

        // Act
        harness.changeRoom(room = LATER_ROOM)
        advance(milliseconds = QUIET_MS)
        harness.session.reportMismatch(revision = SHOWN_REVISION, component = COMPONENT)
        harness.changeSpace(space = RETRY_ROOM)
        harness.changeRoom(room = RETRY_ROOM)
        harness.session.retry()
        runCurrent()
        decoding.release()
        advance(milliseconds = QUIET_MS)

        // Assert
        val expected = listOf(
            ConsumerMessage.OpenScreen(screen = SCREEN, viewport = SPACE),
            ConsumerMessage.ScreenApplied(revision = SHOWN_REVISION, shown = true),
            ConsumerMessage.ViewportChanged(viewport = LATER_ROOM),
            ConsumerMessage.OpenScreen(screen = SCREEN, viewport = RETRY_ROOM),
        )
        assertEquals(expected = expected, actual = harness.connection.messagesAfterIntroduction())
    }
}
