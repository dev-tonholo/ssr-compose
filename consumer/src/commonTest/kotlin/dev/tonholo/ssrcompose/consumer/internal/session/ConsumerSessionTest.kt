@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.consumer.ScreenProblem
import dev.tonholo.ssrcompose.consumer.internal.session.Harness.Opening
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.core.document.Viewport
import dev.tonholo.ssrcompose.core.handshake.Answer
import dev.tonholo.ssrcompose.core.handshake.ContractVersion
import dev.tonholo.ssrcompose.core.handshake.Introduction
import dev.tonholo.ssrcompose.core.handshake.RefusalKind
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val OTHER_SCREEN = "profile"
private const val REASON = "Please update the app"
private const val FIRST_ITEM_ID = 2
private const val LARGE_SCREEN_COMPONENTS = 10_000
private const val FOREIGN_CANCELLATION = "The transport cancelled its read"

private val NO_WINDOW = DEVICE.copy(screenWidthPx = 0, screenHeightPx = 0)
private val ROTATED = DEVICE.copy(screenWidthPx = 2400, screenHeightPx = 1080)

// DEVICE's window of 1080 by 2400 px at density 2.5, and ROTATED's 2400 by 1080 px, in dp.
private val DEVICE_VIEWPORT = Viewport(width = 432f, height = 960f)
private val ROTATED_VIEWPORT = Viewport(width = 960f, height = 432f)
private val REFUSED = ProducerMessage.Answered(
    answer = Answer.Refused(kind = RefusalKind.CatalogVersionNotSupported, reason = REASON),
)
private val UNREADABLE_FRAME = byteArrayOf(1, 2, 3)

class ConsumerSessionTest {
    @Test
    fun `given a window, when the session starts, then the first frame introduces the app`() = runTest {
        // Arrange
        val harness = Harness(scope = this)

        // Act
        harness.start()
        runCurrent()

        // Assert
        val expected = Introduction(
            contractVersion = CONTRACT_VERSION_OF_JSON_CODEC,
            catalogVersion = CATALOG_VERSION,
            app = APP,
            device = DEVICE,
        )
        assertEquals(expected = expected, actual = harness.connection.introduction())
    }

    @Test
    fun `given a window size of zero, when the session starts, then it opens no connection`() = runTest {
        // Arrange
        val harness = Harness(scope = this, device = NO_WINDOW)

        // Act
        harness.start()
        runCurrent()

        // Assert
        assertEquals(expected = 0, actual = harness.opened)
        assertEquals(expected = SessionState.Connecting, actual = harness.session.state.value)
    }

    @Test
    fun `given a window of zero width only, when the session starts, then it opens no connection`() = runTest {
        // Arrange
        val harness = Harness(scope = this, device = DEVICE.copy(screenWidthPx = 0))

        // Act
        harness.start()
        runCurrent()

        // Assert
        assertEquals(expected = 0, actual = harness.opened)
    }

    @Test
    fun `given a window of zero height only, when the session starts, then it opens no connection`() = runTest {
        // Arrange
        val harness = Harness(scope = this, device = DEVICE.copy(screenHeightPx = 0))

        // Act
        harness.start()
        runCurrent()

        // Assert
        assertEquals(expected = 0, actual = harness.opened)
    }

    @Test
    fun `given a window that gets its size, when the size arrives, then the app is introduced with it`() = runTest {
        // Arrange
        val harness = Harness(scope = this, device = NO_WINDOW)
        harness.start()
        runCurrent()

        // Act
        harness.changeDevice(device = DEVICE)

        // Assert
        assertEquals(expected = DEVICE, actual = harness.connection.introduction().device)
    }

    @Test
    fun `given no answer yet, when the session waits, then it sends nothing after the introduction`() = runTest {
        // Arrange
        val harness = Harness(scope = this)

        // Act
        harness.start()
        runCurrent()

        // Assert
        assertEquals(expected = 1, actual = harness.connection.sent.size)
    }

    @Test
    fun `given an accepted app, when the answer arrives, then the session opens the screen`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        harness.start()
        runCurrent()

        // Act
        harness.accept()

        // Assert
        assertEquals(
            expected = listOf<ConsumerMessage>(ConsumerMessage.OpenScreen(screen = SCREEN, viewport = DEVICE_VIEWPORT)),
            actual = harness.connection.messagesAfterIntroduction(),
        )
    }

    @Test
    fun `given a device change after acceptance, when the screen is asked again, then it opens in the new window`() =
        runTest {
            // Arrange
            val harness = Harness(scope = this)
            harness.start()
            runCurrent()
            harness.accept()
            harness.changeDevice(device = ROTATED)
            runCurrent()

            // Act
            harness.session.retry()
            runCurrent()

            // Assert
            assertEquals(
                expected = ConsumerMessage.OpenScreen(screen = SCREEN, viewport = ROTATED_VIEWPORT),
                actual = harness.connection.messagesAfterIntroduction().last(),
            )
        }

    @Test
    fun `given an open screen, when each Screen arrives, then the state shows its document`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        harness.start()
        runCurrent()
        harness.accept()

        // Act
        harness.deliverScreen(document = DOCUMENT)
        val first = harness.showing()
        harness.deliverScreen(document = OTHER_DOCUMENT)
        val second = harness.showing()

        // Assert
        assertEquals(expected = DOCUMENT, actual = first.document)
        assertEquals(expected = OTHER_DOCUMENT, actual = second.document)
    }

    @Test
    fun `given an open screen, when a Screen of another name arrives, then the state does not change`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        harness.start()
        runCurrent()
        harness.accept()
        harness.deliverScreen(document = DOCUMENT)

        // Act
        harness.deliverScreen(document = OTHER_DOCUMENT, screen = OTHER_SCREEN)

        // Assert
        assertEquals(expected = DOCUMENT, actual = harness.showing().document)
    }

    @Test
    fun `given no answer yet, when a Screen arrives, then the answer is unreadable`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        harness.start()
        runCurrent()

        // Act
        harness.deliverScreen()

        // Assert
        assertEquals(expected = ScreenProblem.AnswerUnreadable, actual = harness.problem())
        assertTrue(actual = harness.connection.closed)
    }

    @Test
    fun `given a refusal, when it arrives, then the state holds it and the connection closes`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        harness.start()
        runCurrent()

        // Act
        harness.connection.deliver(message = REFUSED)
        runCurrent()

        // Assert
        assertEquals(
            expected = ScreenProblem.Refused(kind = RefusalKind.CatalogVersionNotSupported, reason = REASON),
            actual = harness.problem(),
        )
        assertTrue(actual = harness.connection.closed)
    }

    @Test
    fun `given a frame the app cannot read, when it arrives, then the answer is unreadable`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        harness.start()
        runCurrent()

        // Act
        harness.connection.deliverFrame(frame = UNREADABLE_FRAME)
        runCurrent()

        // Assert
        assertEquals(expected = ScreenProblem.AnswerUnreadable, actual = harness.problem())
        assertTrue(actual = harness.connection.closed)
    }

    @Test
    fun `given an answer with another contract version, when it arrives, then the answer is unreadable`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        harness.start()
        runCurrent()
        val otherVersion = ContractVersion(value = CONTRACT_VERSION_OF_JSON_CODEC.value + 1)

        // Act
        harness.connection.deliver(
            message = ProducerMessage.Answered(answer = Answer.Accepted(contractVersion = otherVersion)),
        )
        runCurrent()

        // Assert
        assertEquals(expected = ScreenProblem.AnswerUnreadable, actual = harness.problem())
        assertTrue(actual = harness.connection.closed)
    }

    @Test
    fun `given no answer yet, when the connection ends, then the connection ended`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        harness.start()
        runCurrent()

        // Act
        harness.connection.end()
        runCurrent()

        // Assert
        assertEquals(expected = ScreenProblem.ConnectionEnded, actual = harness.problem())
    }

    @Test
    fun `given an accepted app, when the connection ends before a Screen, then the connection ended`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        harness.start()
        runCurrent()
        harness.accept()

        // Act
        harness.connection.end()
        runCurrent()

        // Assert
        assertEquals(expected = ScreenProblem.ConnectionEnded, actual = harness.problem())
    }

    @Test
    fun `given a shown screen, when the connection ends, then the connection ended`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        harness.start()
        runCurrent()
        harness.accept()
        harness.deliverScreen()
        harness.handleLastFrame()

        // Act
        harness.connection.end()
        runCurrent()

        // Assert
        assertEquals(expected = ScreenProblem.ConnectionEnded, actual = harness.problem())
    }

    @Test
    fun `given an unhandled frame, when the connection ends, then the end is seen once the frame is handled`() =
        runTest {
            // Arrange
            val harness = acceptedHarness()
            harness.deliverScreen()
            harness.connection.end()
            runCurrent()
            val stateBeforeHandled = harness.session.state.value

            // Act
            harness.handleLastFrame()

            // Assert
            assertIs<SessionState.Showing>(value = stateBeforeHandled)
            assertEquals(expected = ScreenProblem.ConnectionEnded, actual = harness.problem())
        }

    @Test
    fun `given an unhandled frame, when ScreenUnavailable arrives, then it is seen once the frame is handled`() =
        runTest {
            // Arrange
            val harness = acceptedHarness()
            harness.deliverScreen()
            harness.connection.deliver(
                message = ProducerMessage.ScreenUnavailable(screen = SCREEN, reason = UNAVAILABLE_REASON),
            )
            runCurrent()
            val stateBeforeHandled = harness.session.state.value

            // Act
            harness.handleLastFrame()

            // Assert
            assertIs<SessionState.Showing>(value = stateBeforeHandled)
            assertEquals(expected = ScreenProblem.Unavailable(reason = UNAVAILABLE_REASON), actual = harness.problem())
        }

    @Test
    fun `given a failing connection, when the app is introduced, then the connection ended`() = runTest {
        // Arrange
        val failing = FakeConnection(failOnSend = true)
        val harness = Harness(scope = this, connections = mutableListOf(failing))

        // Act
        harness.start()
        runCurrent()

        // Assert
        assertEquals(expected = ScreenProblem.ConnectionEnded, actual = harness.problem())
        assertTrue(actual = failing.closed)
    }

    @Test
    fun `given a connection that cannot open, when the session starts, then the connection ended`() = runTest {
        // Arrange
        val harness = Harness(scope = this, openFailure = IllegalStateException("No network"))

        // Act
        harness.start()
        runCurrent()

        // Assert
        assertEquals(expected = ScreenProblem.ConnectionEnded, actual = harness.problem())
    }

    @Test
    fun `given a retry while opening, when the open fails, then the session waits for another retry`() = runTest {
        // Arrange
        val harness = Harness(scope = this, opening = Opening.Cancellable)
        harness.start()
        runCurrent()
        harness.session.retry()

        // Act
        harness.failOpening(cause = IllegalStateException("No network"))

        // Assert
        assertEquals(expected = ScreenProblem.ConnectionEnded, actual = harness.problem())
    }

    @Test
    fun `given an open screen, when ScreenUnavailable arrives, then the state holds its reason`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        harness.start()
        runCurrent()
        harness.accept()

        // Act
        harness.deliverUnavailable()

        // Assert
        assertEquals(expected = ScreenProblem.Unavailable(reason = UNAVAILABLE_REASON), actual = harness.problem())
    }

    @Test
    fun `given an unavailable screen, when a Screen arrives, then the session shows it`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        harness.start()
        runCurrent()
        harness.accept()
        harness.deliverUnavailable()

        // Act
        harness.deliverScreen(document = DOCUMENT)

        // Assert
        assertEquals(expected = DOCUMENT, actual = harness.showing().document)
    }

    @Test
    fun `given an accepted app, when a device value changes, then the producer is told`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        harness.start()
        runCurrent()
        harness.accept()

        // Act
        harness.changeDevice(device = ROTATED)

        // Assert
        assertEquals(
            expected = ConsumerMessage.DeviceChanged(device = ROTATED),
            actual = harness.connection.messagesAfterIntroduction().last(),
        )
    }

    @Test
    fun `given no answer yet, when a device value changes, then the producer is not told`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        harness.start()
        runCurrent()

        // Act
        harness.changeDevice(device = ROTATED)

        // Assert
        assertEquals(expected = 1, actual = harness.connection.sent.size)
    }

    @Test
    fun `given an accepted app, when the window size drops to zero, then the producer is not told`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        harness.start()
        runCurrent()
        harness.accept()

        // Act
        harness.changeDevice(device = NO_WINDOW)

        // Assert
        assertEquals(
            expected = listOf<ConsumerMessage>(ConsumerMessage.OpenScreen(screen = SCREEN, viewport = DEVICE_VIEWPORT)),
            actual = harness.connection.messagesAfterIntroduction(),
        )
    }

    @Test
    fun `given a handshake in progress, when the session is cancelled, then the connection closes`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        val running = harness.start()
        runCurrent()

        // Act
        running.cancel()
        runCurrent()

        // Assert
        assertTrue(actual = harness.connection.closed)
    }

    @Test
    fun `given a refusal, when the user retries, then the app is introduced again on a new connection`() = runTest {
        // Arrange
        val second = FakeConnection()
        val harness = Harness(scope = this, connections = mutableListOf(FakeConnection(), second))
        harness.start()
        runCurrent()
        harness.connection.deliver(message = REFUSED)
        runCurrent()

        // Act
        harness.session.retry()
        runCurrent()

        // Assert
        assertEquals(expected = DEVICE, actual = second.introduction().device)
        assertEquals(expected = SessionState.Connecting, actual = harness.session.state.value)
    }

    @Test
    fun `given an unavailable screen, when the user retries, then the same connection asks again`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        harness.start()
        runCurrent()
        harness.accept()
        harness.deliverUnavailable()

        // Act
        harness.session.retry()
        runCurrent()

        // Assert
        val openScreen = ConsumerMessage.OpenScreen(screen = SCREEN, viewport = DEVICE_VIEWPORT)
        assertEquals(
            expected = listOf<ConsumerMessage>(openScreen, openScreen),
            actual = harness.connection.messagesAfterIntroduction(),
        )
        assertEquals(expected = 1, actual = harness.opened)
        assertEquals(expected = SessionState.Connecting, actual = harness.session.state.value)
    }

    @Test
    fun `given a mismatch, when the next Screen arrives, then the state shows it`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        harness.start()
        runCurrent()
        harness.accept()
        harness.deliverScreen(document = DOCUMENT)
        harness.session.reportMismatch(revision = harness.showing().revision, component = COMPONENT)

        // Act
        harness.deliverScreen(document = OTHER_DOCUMENT)

        // Assert
        assertEquals(expected = OTHER_DOCUMENT, actual = harness.showing().document)
    }

    @Test
    fun `given a mismatch, when the user retries, then the screen is asked for again`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        harness.start()
        runCurrent()
        harness.accept()
        harness.deliverScreen(document = DOCUMENT)
        harness.session.reportMismatch(revision = harness.showing().revision, component = COMPONENT)

        // Act
        harness.session.retry()
        runCurrent()

        // Assert
        val openScreen = ConsumerMessage.OpenScreen(screen = SCREEN, viewport = DEVICE_VIEWPORT)
        assertEquals(
            expected = listOf(openScreen, openScreen),
            actual = harness.connection.messagesAfterIntroduction().filterIsInstance<ConsumerMessage.OpenScreen>(),
        )
    }

    @Test
    fun `given an accepted app, when Accepted arrives again, then the screen is opened once`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        harness.start()
        runCurrent()
        harness.accept()

        // Act
        harness.accept()

        // Assert
        assertEquals(
            expected = listOf<ConsumerMessage>(ConsumerMessage.OpenScreen(screen = SCREEN, viewport = DEVICE_VIEWPORT)),
            actual = harness.connection.messagesAfterIntroduction(),
        )
    }

    @Test
    fun `given no answer yet, when ScreenUnavailable arrives, then the answer is unreadable`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        harness.start()
        runCurrent()

        // Act
        harness.deliverUnavailable()

        // Assert
        assertEquals(expected = ScreenProblem.AnswerUnreadable, actual = harness.problem())
        assertTrue(actual = harness.connection.closed)
    }

    @Test
    fun `given a shown screen, when ScreenUnavailable of another name arrives, then the screen stays`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        harness.start()
        runCurrent()
        harness.accept()
        harness.deliverScreen(document = DOCUMENT)

        // Act
        harness.deliverUnavailable(screen = OTHER_SCREEN)

        // Assert
        assertEquals(expected = DOCUMENT, actual = harness.showing().document)
    }

    @Test
    fun `given a screen with thousands of components, when it arrives, then the state holds all of them`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        harness.start()
        runCurrent()
        harness.accept()
        val items = Array(size = LARGE_SCREEN_COMPONENTS) { index ->
            componentNode(id = FIRST_ITEM_ID + index, name = "Item$index")
        }
        val large = documentOf(*items)

        // Act
        harness.deliverScreen(document = large)

        // Assert
        assertEquals(expected = large, actual = harness.showing().document)
    }

    @Test
    fun `given a retry during the handshake, when the app is refused, then the session waits for the user`() = runTest {
        // Arrange
        val harness = Harness(scope = this, connections = mutableListOf(FakeConnection(), FakeConnection()))
        harness.start()
        runCurrent()
        harness.session.retry()

        // Act
        harness.connection.deliver(message = REFUSED)
        runCurrent()

        // Assert
        assertEquals(expected = 1, actual = harness.opened)
        assertIs<ScreenProblem.Refused>(value = harness.problem())
    }

    @Test
    fun `given a connection that fails to close, when the app is refused, then the connection ended`() = runTest {
        // Arrange
        val failing = FakeConnection(failOnClose = true)
        val harness = Harness(scope = this, connections = mutableListOf(failing))
        harness.start()
        runCurrent()

        // Act
        failing.deliver(message = REFUSED)
        runCurrent()

        // Assert
        assertEquals(expected = ScreenProblem.ConnectionEnded, actual = harness.problem())
    }

    @Test
    fun `given an accepted app, when a refusal arrives, then the session ends as refused`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        harness.start()
        runCurrent()
        harness.accept()

        // Act
        harness.connection.deliver(message = REFUSED)
        runCurrent()

        // Assert
        assertIs<ScreenProblem.Refused>(value = harness.problem())
        assertTrue(actual = harness.connection.closed)
    }

    @Test
    fun `given a window that hides and returns, when it returns, then the producer is told once`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        harness.start()
        runCurrent()
        harness.accept()

        // Act
        harness.changeDevice(device = ROTATED)
        harness.changeDevice(device = NO_WINDOW)
        harness.changeDevice(device = ROTATED)

        // Assert
        val changes = harness.connection.messagesAfterIntroduction().filterIsInstance<ConsumerMessage.DeviceChanged>()
        assertEquals(expected = listOf(ConsumerMessage.DeviceChanged(device = ROTATED)), actual = changes)
    }

    @Test
    fun `given no answer yet, when the connection ends in a cancellation, then the connection ended`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        harness.start()
        runCurrent()

        // Act
        harness.connection.endWith(cause = CancellationException(FOREIGN_CANCELLATION))
        runCurrent()

        // Assert
        assertEquals(expected = ScreenProblem.ConnectionEnded, actual = harness.problem())
    }

    @Test
    fun `given an accepted app, when the connection ends in a cancellation, then the connection ended`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        harness.start()
        runCurrent()
        harness.accept()

        // Act
        harness.connection.endWith(cause = CancellationException(FOREIGN_CANCELLATION))
        runCurrent()

        // Assert
        assertEquals(expected = ScreenProblem.ConnectionEnded, actual = harness.problem())
    }

    @Test
    fun `given a foreign cancellation, when the user retries, then the app is introduced again`() = runTest {
        // Arrange
        val second = FakeConnection()
        val harness = Harness(scope = this, connections = mutableListOf(FakeConnection(), second))
        harness.start()
        runCurrent()
        harness.connection.endWith(cause = CancellationException(FOREIGN_CANCELLATION))
        runCurrent()

        // Act
        harness.session.retry()
        runCurrent()

        // Assert
        assertEquals(expected = DEVICE, actual = second.introduction().device)
    }

    @Test
    fun `given a handshake in progress, when the session is cancelled, then it ends without a problem`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        val running = harness.start()
        runCurrent()

        // Act
        running.cancel()
        runCurrent()

        // Assert
        assertFalse(actual = running.isActive)
        assertEquals(expected = SessionState.Connecting, actual = harness.session.state.value)
    }

    @Test
    fun `given a connection opening, when the session is cancelled, then the opening is cancelled`() = runTest {
        // Arrange
        val harness = Harness(scope = this, opening = Opening.Cancellable)
        val running = harness.start()
        runCurrent()

        // Act
        running.cancel()
        runCurrent()

        // Assert
        assertTrue(actual = harness.openCancelled)
        assertTrue(actual = running.isCompleted)
    }

    @Test
    fun `given an open that ignores cancel, when it opens late, then the connection closes unused`() = runTest {
        // Arrange
        val harness = Harness(scope = this, opening = Opening.IgnoringCancellation)
        val running = harness.start()
        runCurrent()

        // Act
        running.cancel()
        runCurrent()
        harness.finishOpening()

        // Assert
        assertTrue(actual = harness.connection.closed)
        assertTrue(actual = harness.connection.sent.isEmpty())
        assertTrue(actual = running.isCompleted)
    }

    @Test
    fun `given a device change while connecting, when accepted, then the newest values are sent`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        harness.start()
        runCurrent()
        harness.changeDevice(device = ROTATED)

        // Act
        harness.accept()

        // Assert
        assertEquals(
            expected = listOf(
                ConsumerMessage.OpenScreen(screen = SCREEN, viewport = DEVICE_VIEWPORT),
                ConsumerMessage.DeviceChanged(device = ROTATED),
            ),
            actual = harness.connection.messagesAfterIntroduction(),
        )
    }

    @Test
    fun `given an accepted app, when a device change send is cancelled, then the connection ended`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        val running = harness.start()
        runCurrent()
        harness.accept()
        harness.connection.sendFailure = CancellationException(FOREIGN_CANCELLATION)

        // Act
        harness.changeDevice(device = ROTATED)

        // Assert
        assertEquals(expected = ScreenProblem.ConnectionEnded, actual = harness.problem())
        assertTrue(actual = harness.connection.closed)
        assertTrue(actual = running.isActive)
    }

    @Test
    fun `given an open screen, when the connection cancels a retry send, then the connection ended`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        val running = harness.start()
        runCurrent()
        harness.accept()
        harness.deliverScreen()
        harness.connection.sendFailure = CancellationException(FOREIGN_CANCELLATION)

        // Act
        harness.session.retry()
        runCurrent()

        // Assert
        assertEquals(expected = ScreenProblem.ConnectionEnded, actual = harness.problem())
        assertTrue(actual = harness.connection.closed)
        assertTrue(actual = running.isActive)
    }

    @Test
    fun `given a send the connection cancelled, when the user retries, then the app is introduced again`() = runTest {
        // Arrange
        val second = FakeConnection()
        val harness = Harness(scope = this, connections = mutableListOf(FakeConnection(), second))
        harness.start()
        runCurrent()
        harness.accept()
        harness.connection.sendFailure = CancellationException(FOREIGN_CANCELLATION)
        harness.changeDevice(device = ROTATED)

        // Act
        harness.session.retry()
        runCurrent()

        // Assert
        assertEquals(expected = ROTATED, actual = second.introduction().device)
    }

    @Test
    fun `given an accepted app, when the session is cancelled, then it ends without a problem and closes`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        val running = harness.start()
        runCurrent()
        harness.accept()

        // Act
        running.cancel()
        runCurrent()

        // Assert
        assertTrue(actual = running.isCompleted)
        assertTrue(actual = harness.connection.closed)
        assertEquals(expected = SessionState.Connecting, actual = harness.session.state.value)
    }

    @Test
    fun `given close will fail, when the session is cancelled, then it stays cancelled without a problem`() = runTest {
        // Arrange
        val connection = FakeConnection(failOnClose = true)
        val harness = Harness(scope = this, connections = mutableListOf(connection))
        val running = harness.start()
        runCurrent()

        // Act
        running.cancel()
        runCurrent()

        // Assert
        assertTrue(actual = running.isCancelled)
        assertTrue(actual = connection.closed)
        assertEquals(expected = SessionState.Connecting, actual = harness.session.state.value)
    }

    @Test
    fun `given a closing connection, when the user retries during close, then the app is introduced again`() = runTest {
        // Arrange
        val second = FakeConnection()
        lateinit var harness: Harness
        val first = FakeConnection(onClose = { harness.session.retry() })
        harness = Harness(scope = this, connections = mutableListOf(first, second))
        harness.start()
        runCurrent()

        // Act
        first.deliver(message = REFUSED)
        runCurrent()

        // Assert
        assertEquals(expected = 2, actual = harness.opened)
        assertEquals(expected = DEVICE, actual = second.introduction().device)
    }

    @Test
    fun `given a retry while connecting, when the app is accepted, then the screen is opened once`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        harness.start()
        runCurrent()
        harness.session.retry()

        // Act
        harness.accept()

        // Assert
        assertEquals(
            expected = listOf(ConsumerMessage.OpenScreen(screen = SCREEN, viewport = DEVICE_VIEWPORT)),
            actual = harness.connection.messagesAfterIntroduction(),
        )
    }
}
