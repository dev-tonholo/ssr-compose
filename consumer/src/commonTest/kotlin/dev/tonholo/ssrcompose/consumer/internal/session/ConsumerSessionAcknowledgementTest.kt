@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.consumer.ScreenProblem
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val SHOWN_REVISION = 1L
private const val PENDING_REVISION = 2L
private const val NEXT_REVISION = 3L
private const val UNKNOWN_REVISION = 9L
private const val HELD_HEIGHT = 99f
private val MEASUREMENT = Measurement(id = COMPONENT_ID, width = 100f, height = 40f)

class ConsumerSessionAcknowledgementTest {
    @Test
    fun `given a shown document, when it is handled, then it is acknowledged once as shown`() = runTest {
        // Arrange
        val harness = showingDocument(revision = SHOWN_REVISION)

        // Act
        harness.handle(revision = SHOWN_REVISION, shown = true)
        harness.handle(revision = SHOWN_REVISION, shown = true)

        // Assert
        val expected = listOf(ConsumerMessage.ScreenApplied(revision = SHOWN_REVISION, shown = true))
        assertEquals(expected = expected, actual = harness.acknowledgementsSent())
    }

    @Test
    fun `given a shown document, when it is handled, then the acknowledgement follows the screen request`() = runTest {
        // Arrange
        val harness = showingDocument(revision = SHOWN_REVISION)

        // Act
        harness.handle(revision = SHOWN_REVISION, shown = true)

        // Assert
        val kinds = harness.connection.messagesAfterIntroduction().map { message -> message::class }
        val expected = listOf(ConsumerMessage.OpenScreen::class, ConsumerMessage.ScreenApplied::class)
        assertEquals(expected = expected, actual = kinds)
    }

    @Test
    fun `given a pending document with a report, when it is handled, then the acknowledgement follows the report`() =
        runTest {
            // Arrange
            val harness = holdingPending(revision = PENDING_REVISION)
            harness.report(revision = PENDING_REVISION, MEASUREMENT)

            // Act
            harness.handle(revision = PENDING_REVISION, shown = false)

            // Assert
            val expected = listOf(
                ConsumerMessage.ComponentMeasured(revision = PENDING_REVISION, components = listOf(MEASUREMENT)),
                ConsumerMessage.ScreenApplied(revision = PENDING_REVISION, shown = false),
            )
            val sent = harness.connection.messagesAfterIntroduction().drop(n = 1)
            assertEquals(expected = expected, actual = sent)
        }

    @Test
    fun `given a pending report held by the rate limit, when it is handled, then the acknowledgement follows it`() =
        runTest {
            // Arrange
            val harness = holdingPending(revision = PENDING_REVISION)
            repeat(times = RATE_LIMIT_MESSAGES) { harness.report(revision = PENDING_REVISION, MEASUREMENT) }
            harness.report(revision = PENDING_REVISION, MEASUREMENT.copy(height = HELD_HEIGHT))

            // Act
            harness.handle(revision = PENDING_REVISION, shown = false)
            advance(milliseconds = RATE_LIMIT_WINDOW_MS)

            // Assert
            val held = ConsumerMessage.ComponentMeasured(
                revision = PENDING_REVISION,
                components = listOf(MEASUREMENT.copy(height = HELD_HEIGHT)),
            )
            val acknowledgement = ConsumerMessage.ScreenApplied(revision = PENDING_REVISION, shown = false)
            assertEquals(expected = listOf(held, acknowledgement), actual = harness.connection.sentAfterWindowFills())
        }

    @Test
    fun `given a pending document that measures nothing, when it is handled, then it is acknowledged as not shown`() =
        runTest {
            // Arrange
            val harness = holdingPending(revision = PENDING_REVISION)

            // Act
            harness.handle(revision = PENDING_REVISION, shown = false)

            // Assert
            val expected = listOf(ConsumerMessage.ScreenApplied(revision = PENDING_REVISION, shown = false))
            assertEquals(expected = expected, actual = harness.acknowledgementsSent())
        }

    @Test
    fun `given a frame not yet handled, when a problem replaces it, then it is acknowledged as not shown`() = runTest {
        // Arrange
        val harness = showingDocument(revision = SHOWN_REVISION)

        // Act
        harness.session.reportMismatch(revision = SHOWN_REVISION, component = COMPONENT)
        runCurrent()

        // Assert
        val expected = listOf(ConsumerMessage.ScreenApplied(revision = SHOWN_REVISION, shown = false))
        assertEquals(expected = expected, actual = harness.acknowledgementsSent())
    }

    @Test
    fun `given a held-aside pending frame, when a mismatch is reported, then it is acknowledged as not shown`() =
        runTest {
            // Arrange
            val harness = holdingPending(revision = PENDING_REVISION)

            // Act
            harness.session.reportMismatch(revision = PENDING_REVISION, component = COMPONENT)
            runCurrent()

            // Assert
            val expected = listOf(ConsumerMessage.ScreenApplied(revision = PENDING_REVISION, shown = false))
            assertEquals(expected = expected, actual = harness.acknowledgementsSent())
        }

    @Test
    fun `given a next frame waiting, when a pending frame with no report is not shown, then it waits for the send`() =
        runTest {
            // Arrange
            val harness = holdingPending(revision = PENDING_REVISION)
            val sendReleased = CompletableDeferred<Unit>()
            harness.connection.beforeSend = { sendReleased.await() }
            harness.offerScreen(revision = NEXT_REVISION)
            runCurrent()

            // Act
            harness.handle(revision = PENDING_REVISION, shown = false)
            val heldWhileSending = harness.session.pendingDocument.value?.revision
            sendReleased.complete(value = Unit)
            runCurrent()

            // Assert
            val expected = listOf(ConsumerMessage.ScreenApplied(revision = PENDING_REVISION, shown = false))
            assertEquals(expected = PENDING_REVISION, actual = heldWhileSending)
            assertEquals(expected = expected, actual = harness.acknowledgementsSent())
            assertEquals(expected = NEXT_REVISION, actual = harness.showing().revision)
        }

    @Test
    fun `given a frame already handled, when a problem replaces it, then it is not acknowledged again`() = runTest {
        // Arrange
        val harness = showingDocument(revision = SHOWN_REVISION)
        harness.handle(revision = SHOWN_REVISION, shown = true)

        // Act
        harness.session.reportMismatch(revision = SHOWN_REVISION, component = COMPONENT)
        runCurrent()

        // Assert
        val expected = listOf(ConsumerMessage.ScreenApplied(revision = SHOWN_REVISION, shown = true))
        assertEquals(expected = expected, actual = harness.acknowledgementsSent())
    }

    @Test
    fun `given a frame not yet handled, when the screen is asked for again, then nothing is acknowledged`() = runTest {
        // Arrange
        val harness = showingDocument(revision = SHOWN_REVISION)

        // Act
        harness.session.retry()
        runCurrent()

        // Assert
        assertEquals(expected = emptyList(), actual = harness.acknowledgementsSent())
    }

    @Test
    fun `given a handled frame, when ScreenUnavailable arrives, then only that frame was acknowledged`() = runTest {
        // Arrange
        val harness = showingDocument(revision = SHOWN_REVISION)

        // Act
        harness.deliverUnavailable()

        // Assert
        val expected = listOf(ConsumerMessage.ScreenApplied(revision = SHOWN_REVISION, shown = true))
        assertEquals(expected = ScreenProblem.Unavailable(reason = UNAVAILABLE_REASON), actual = harness.problem())
        assertEquals(expected = expected, actual = harness.acknowledgementsSent())
    }

    @Test
    fun `given a handled frame acknowledged behind a held report, when a mismatch replaces it, then it is sent`() =
        runTest {
            // Arrange
            val harness = showingDocumentWithHeldReport()
            harness.handle(revision = SHOWN_REVISION, shown = true)

            // Act
            harness.session.reportMismatch(revision = SHOWN_REVISION, component = COMPONENT)
            runCurrent()

            // Assert
            val expected = listOf(ConsumerMessage.ScreenApplied(revision = SHOWN_REVISION, shown = true))
            assertEquals(expected = ScreenProblem.Mismatch(component = COMPONENT), actual = harness.problem())
            assertEquals(expected = expected, actual = harness.acknowledgementsSent())
        }

    @Test
    fun `given a handled frame acknowledged behind a held report, when ScreenUnavailable arrives, then it is sent`() =
        runTest {
            // Arrange
            val harness = showingDocumentWithHeldReport()
            harness.handle(revision = SHOWN_REVISION, shown = true)

            // Act
            harness.connection.deliver(
                message = ProducerMessage.ScreenUnavailable(screen = SCREEN, reason = UNAVAILABLE_REASON),
            )
            runCurrent()

            // Assert
            val expected = listOf(ConsumerMessage.ScreenApplied(revision = SHOWN_REVISION, shown = true))
            assertEquals(expected = ScreenProblem.Unavailable(reason = UNAVAILABLE_REASON), actual = harness.problem())
            assertEquals(expected = expected, actual = harness.acknowledgementsSent())
        }

    @Test
    fun `given a revision the session does not hold, when it is handled, then nothing is acknowledged`() = runTest {
        // Arrange
        val harness = showingDocument(revision = SHOWN_REVISION)

        // Act
        harness.handle(revision = UNKNOWN_REVISION, shown = true)

        // Assert
        assertEquals(expected = emptyList(), actual = harness.acknowledgementsSent())
    }
}

private fun Harness.acknowledgementsSent(): List<ConsumerMessage.ScreenApplied> =
    connection.messagesAfterIntroduction().filterIsInstance<ConsumerMessage.ScreenApplied>()

private fun FakeConnection.sentAfterWindowFills(): List<ConsumerMessage> =
    messagesAfterIntroduction().drop(n = 1 + RATE_LIMIT_MESSAGES)

private fun TestScope.showingDocumentWithHeldReport(): Harness {
    val harness = showingDocument(revision = SHOWN_REVISION)
    harness.report(revision = SHOWN_REVISION, MEASUREMENT)
    harness.report(revision = SHOWN_REVISION, MEASUREMENT.copy(height = HELD_HEIGHT))
    return harness
}
