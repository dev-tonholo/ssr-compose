@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.consumer.ScreenProblem
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageCodec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val SHOWN_REVISION = 3L
private const val PENDING_REVISION = 4L
private const val NEXT_PENDING_REVISION = 5L
private const val EARLY_COMPONENT_ID = 3
private const val NEW_COMPONENT_ID = 4
private const val MEASURED_WIDTH = 100f
private const val MEASURED_HEIGHT = 40f
private const val SETTLED_HEIGHT = 44f
private const val SEND_MS = 30L
private const val SHOWN_INTERVAL_MS = 50L
private val MEASUREMENT = Measurement(id = COMPONENT_ID, width = MEASURED_WIDTH, height = MEASURED_HEIGHT)
private val SETTLED_MEASUREMENT = MEASUREMENT.copy(height = SETTLED_HEIGHT)
private val ASKING_DOCUMENT = documentOf(componentNode(id = COMPONENT_ID, name = COMPONENT).copy(measured = false))

class ConsumerSessionConfirmedShowTest {
    @Test
    fun `given a pending document whose report is still being sent, when confirmed, then it is shown at once`() =
        runTest {
            // Arrange
            val harness = acceptedHarness()
            harness.deliverScreen(document = ASKING_DOCUMENT, revision = PENDING_REVISION, pending = true)
            harness.connection.beforeSend = { delay(timeMillis = SEND_MS) }
            harness.session.reportMeasurements(revision = PENDING_REVISION, components = listOf(MEASUREMENT))

            // Act
            harness.session.confirmPending(revision = PENDING_REVISION)

            // Assert
            assertEquals(expected = emptyList(), actual = harness.reportsSent())
            assertNull(actual = harness.session.pendingDocument.value)
            val shown = harness.showing()
            assertEquals(expected = PENDING_REVISION, actual = shown.revision)
            assertTrue(actual = shown.applied.componentsById.getValue(key = COMPONENT_ID).measured)
            assertTrue(actual = shown.applied.askedIds.isEmpty())
        }

    @Test
    fun `given a shown document whose report waits, when the screen is unavailable, then the report goes first`() =
        runTest {
            // Arrange
            val release = CompletableDeferred<Unit>()
            val harness = shownBehindASlowSend(release = release)

            // Act
            harness.deliverUnavailable()
            release.complete(value = Unit)
            runCurrent()

            // Assert
            assertEquals(expected = reportThenShown(MEASUREMENT), actual = harness.sentAfterTheShownAnswer())
        }

    @Test
    fun `given a shown document whose report still waits, when a component mismatches, then the report goes first`() =
        runTest {
            // Arrange
            val release = CompletableDeferred<Unit>()
            val harness = shownBehindASlowSend(release = release)

            // Act
            harness.session.reportMismatch(revision = PENDING_REVISION, component = COMPONENT)
            release.complete(value = Unit)
            runCurrent()

            // Assert
            assertEquals(expected = reportThenShown(MEASUREMENT), actual = harness.sentAfterTheShownAnswer())
        }

    @Test
    fun `given a report held by the rate limit, when a shown screen becomes unavailable, then the report goes first`() =
        runTest {
            // Arrange
            val harness = shownWithAReportOverTheLimit()

            // Act
            harness.deliverUnavailable()
            advance(milliseconds = RATE_LIMIT_WINDOW_MS - 1)
            val inTheFirstSecond = harness.connection.messagesAfterIntroduction().drop(n = 1)
            advance(milliseconds = 1)

            // Assert
            assertEquals(expected = RATE_LIMIT_MESSAGES, actual = inTheFirstSecond.size)
            assertEquals(
                expected = reportThenShown(SETTLED_MEASUREMENT),
                actual = harness.connection.messagesAfterIntroduction().drop(n = 1 + RATE_LIMIT_MESSAGES),
            )
        }

    @Test
    fun `given an unanswered pending report still waiting, when a mismatch replaces it, then the report goes first`() =
        runTest {
            // Arrange
            val release = CompletableDeferred<Unit>()
            val harness = holdingPendingThatSendsLater()
            harness.connection.beforeSend = { release.await() }
            harness.report(revision = PENDING_REVISION, MEASUREMENT)
            harness.report(revision = PENDING_REVISION, SETTLED_MEASUREMENT)

            // Act
            harness.session.reportMismatch(revision = PENDING_REVISION, component = COMPONENT)
            release.complete(value = Unit)
            runCurrent()

            // Assert
            val expected = listOf(
                ConsumerMessage.ComponentMeasured(revision = PENDING_REVISION, components = listOf(MEASUREMENT)),
                ConsumerMessage.ComponentMeasured(
                    revision = PENDING_REVISION,
                    components = listOf(SETTLED_MEASUREMENT),
                ),
                ConsumerMessage.ScreenApplied(revision = PENDING_REVISION, shown = false),
            )
            assertEquals(expected = expected, actual = harness.connection.messagesAfterIntroduction().drop(n = 1))
        }

    @Test
    fun `given a report kept by a problem, when a new conversation starts, then nothing of the old one is sent`() =
        runTest {
            // Arrange
            val second = FakeConnection()
            val harness = shownWithAReportOverTheLimit(connections = mutableListOf(FakeConnection(), second))
            harness.deliverUnavailable()
            harness.connection.end()
            runCurrent()

            // Act
            harness.session.retry()
            runCurrent()
            second.deliver(message = ACCEPTED)
            advance(milliseconds = RATE_LIMIT_WINDOW_MS)

            // Assert
            val kinds = second.messagesAfterIntroduction().map { message -> message::class }
            assertEquals(expected = listOf(ConsumerMessage.OpenScreen::class), actual = kinds)
        }

    @Test
    fun `given a document shown before its report left, when handled as shown, then the report goes first`() =
        runTest {
            // Arrange
            val harness = holdingPendingThatSendsLater()
            harness.session.reportMeasurements(revision = PENDING_REVISION, components = listOf(MEASUREMENT))
            harness.session.confirmPending(revision = PENDING_REVISION)
            val reportsSentWhenShown = harness.reportsSent()

            // Act
            harness.handle(revision = PENDING_REVISION, shown = true)

            // Assert
            assertEquals(expected = emptyList(), actual = reportsSentWhenShown)
            assertEquals(
                expected = listOf(
                    ConsumerMessage.ComponentMeasured(revision = PENDING_REVISION, components = listOf(MEASUREMENT)),
                    ConsumerMessage.ScreenApplied(revision = PENDING_REVISION, shown = true),
                ),
                actual = harness.connection.messagesAfterIntroduction().drop(n = 1),
            )
        }

    @Test
    fun `given a confirmed document, when its report fails to send, then ConnectionEnded replaces it unanswered`() =
        runTest {
            // Arrange
            val harness = holdingPendingThatSendsLater(codec = FakeReportFailingCodec())
            harness.session.reportMeasurements(revision = PENDING_REVISION, components = listOf(MEASUREMENT))
            harness.session.confirmPending(revision = PENDING_REVISION)
            val shownRevision = harness.showing().revision

            // Act
            harness.handle(revision = PENDING_REVISION, shown = true)

            // Assert
            assertEquals(expected = PENDING_REVISION, actual = shownRevision)
            assertEquals(expected = ScreenProblem.ConnectionEnded, actual = harness.problem())
            assertEquals(expected = emptyList(), actual = harness.acknowledgements())
        }

    @Test
    fun `given a report sent less than 50 ms ago, when a document is confirmed, then its report does not wait`() =
        runTest {
            // Arrange
            val harness = holdingPendingThatSendsLater()
            harness.report(revision = PENDING_REVISION, MEASUREMENT)
            harness.session.reportMeasurements(revision = PENDING_REVISION, components = listOf(SETTLED_MEASUREMENT))

            // Act
            harness.session.confirmPending(revision = PENDING_REVISION)
            runCurrent()

            // Assert
            val expected = listOf(MEASUREMENT, SETTLED_MEASUREMENT).map { measurement ->
                ConsumerMessage.ComponentMeasured(revision = PENDING_REVISION, components = listOf(measurement))
            }
            assertEquals(expected = expected, actual = harness.reportsSent())
        }

    @Test
    fun `given a confirmed document handled before its report left, when sent, then the answer does not wait`() =
        runTest {
            // Arrange
            val harness = holdingPendingThatSendsLater()
            harness.report(revision = PENDING_REVISION, MEASUREMENT)
            harness.session.reportMeasurements(revision = PENDING_REVISION, components = listOf(SETTLED_MEASUREMENT))
            harness.session.confirmPending(revision = PENDING_REVISION)

            // Act
            harness.handle(revision = PENDING_REVISION, shown = true)

            // Assert
            assertEquals(
                expected = listOf(ConsumerMessage.ScreenApplied(revision = PENDING_REVISION, shown = true)),
                actual = harness.acknowledgements(),
            )
        }

    @Test
    fun `given a report sent under 50 ms ago, when a pending document is declined, then its answer does not wait`() =
        runTest {
            // Arrange
            val harness = holdingPendingThatSendsLater()
            harness.report(revision = PENDING_REVISION, MEASUREMENT)
            harness.session.reportMeasurements(revision = PENDING_REVISION, components = listOf(SETTLED_MEASUREMENT))

            // Act
            harness.handle(revision = PENDING_REVISION, shown = false)

            // Assert
            assertEquals(
                expected = listOf(ConsumerMessage.ScreenApplied(revision = PENDING_REVISION, shown = false)),
                actual = harness.acknowledgements(),
            )
        }

    @Test
    fun `given a confirmed revision number reused by a new conversation, when reported again, then it waits 50 ms`() =
        runTest {
            // Arrange
            val second = FakeConnection()
            val harness = Harness(scope = this, connections = mutableListOf(FakeConnection(), second))
            harness.start()
            runCurrent()
            harness.accept()
            harness.deliverScreen(document = ASKING_DOCUMENT, revision = PENDING_REVISION, pending = true)
            harness.report(revision = PENDING_REVISION, MEASUREMENT)
            harness.session.confirmPending(revision = PENDING_REVISION)
            harness.handle(revision = PENDING_REVISION, shown = true)
            harness.connection.end()
            runCurrent()
            harness.session.retry()
            runCurrent()
            second.deliver(message = ACCEPTED)
            runCurrent()
            harness.deliverScreen(revision = PENDING_REVISION, on = second)
            advance(milliseconds = SHOWN_INTERVAL_MS)
            harness.report(revision = PENDING_REVISION, MEASUREMENT)

            // Act
            harness.report(revision = PENDING_REVISION, SETTLED_MEASUREMENT)

            // Assert
            assertEquals(expected = 1, actual = harness.reportsSent(on = second).size)
        }

    @Test
    fun `given a confirmed pending document, when handled as shown, then ScreenApplied shown true is sent`() = runTest {
        // Arrange
        val unmeasured = componentNode(id = COMPONENT_ID, name = COMPONENT).copy(measured = false)
        val harness = acceptedHarness()
        harness.deliverScreen(document = documentOf(unmeasured), revision = PENDING_REVISION, pending = true)
        val measurement = Measurement(id = COMPONENT_ID, width = MEASURED_WIDTH, height = MEASURED_HEIGHT)
        harness.session.reportMeasurements(revision = PENDING_REVISION, components = listOf(measurement))

        // Act
        harness.session.confirmPending(revision = PENDING_REVISION)
        harness.handle(revision = PENDING_REVISION, shown = true)

        // Assert
        val acknowledgements = harness.connection
            .messagesAfterIntroduction()
            .filterIsInstance<ConsumerMessage.ScreenApplied>()
        assertEquals(
            expected = listOf(ConsumerMessage.ScreenApplied(revision = PENDING_REVISION, shown = true)),
            actual = acknowledgements,
        )
    }

    @Test
    fun `given a pending document replaced by a mismatch, when confirmed after, then the problem stays`() = runTest {
        // Arrange
        val harness = acceptedHarness()
        harness.deliverScreen(document = ASKING_DOCUMENT, revision = PENDING_REVISION, pending = true)
        harness.report(revision = PENDING_REVISION, MEASUREMENT)
        harness.session.reportMismatch(revision = PENDING_REVISION, component = COMPONENT)

        // Act
        harness.session.confirmPending(revision = PENDING_REVISION)

        // Assert
        assertEquals(expected = ScreenProblem.Mismatch(component = COMPONENT), actual = harness.problem())
        assertNull(actual = harness.session.pendingDocument.value)
    }

    @Test
    fun `given a pending update after a shown document, when confirmed, then it keeps joined changes`() =
        runTest {
            // Arrange
            val existing = componentNode(id = COMPONENT_ID, name = COMPONENT)
            val earlier = componentNode(id = EARLY_COMPONENT_ID, name = OTHER_COMPONENT).copy(measured = false)
            val later = componentNode(id = NEW_COMPONENT_ID, name = OTHER_COMPONENT).copy(measured = false)
            val harness = showingDocument(revision = SHOWN_REVISION)
            harness.deliverScreen(
                document = documentOf(existing, earlier),
                revision = PENDING_REVISION,
                pending = true,
            )
            harness.handle(revision = PENDING_REVISION, shown = false)
            harness.deliverScreen(
                document = documentOf(existing, earlier, later),
                revision = NEXT_PENDING_REVISION,
                pending = true,
            )
            val measurement = Measurement(id = NEW_COMPONENT_ID, width = MEASURED_WIDTH, height = MEASURED_HEIGHT)
            harness.session.reportMeasurements(revision = NEXT_PENDING_REVISION, components = listOf(measurement))

            // Act
            harness.session.confirmPending(revision = NEXT_PENDING_REVISION)

            // Assert
            val shown = harness.showing()
            assertEquals(expected = NEXT_PENDING_REVISION, actual = shown.revision)
            assertEquals(
                expected = setOf(EARLY_COMPONENT_ID, NEW_COMPONENT_ID),
                actual = shown.changes.changedComponentIds,
            )
            assertTrue(actual = shown.applied.componentsById.getValue(key = NEW_COMPONENT_ID).measured)
            assertTrue(actual = shown.applied.askedIds.isEmpty())
        }

    @Test
    fun `given a pending document already handled as not shown, when confirmPending runs, then it is not promoted`() =
        runTest {
            // Arrange
            val unmeasured = componentNode(id = COMPONENT_ID, name = COMPONENT).copy(measured = false)
            val harness = showingDocument(revision = SHOWN_REVISION)
            harness.deliverScreen(document = documentOf(unmeasured), revision = PENDING_REVISION, pending = true)
            val measurement = Measurement(id = COMPONENT_ID, width = MEASURED_WIDTH, height = MEASURED_HEIGHT)
            harness.session.reportMeasurements(revision = PENDING_REVISION, components = listOf(measurement))
            harness.handle(revision = PENDING_REVISION, shown = false)

            // Act
            harness.session.confirmPending(revision = PENDING_REVISION)

            // Assert
            assertEquals(expected = SHOWN_REVISION, actual = harness.showing().revision)
            assertEquals(expected = PENDING_REVISION, actual = harness.session.pendingDocument.value?.revision)
        }

    @Test
    fun `given a report that failed to send, when its document is confirmed after, then ConnectionEnded stays`() =
        runTest {
            // Arrange
            val harness = acceptedHarness(codec = FakeReportFailingCodec())
            harness.deliverScreen(document = ASKING_DOCUMENT, revision = PENDING_REVISION, pending = true)
            harness.report(revision = PENDING_REVISION, MEASUREMENT)

            // Act
            harness.session.confirmPending(revision = PENDING_REVISION)

            // Assert
            assertEquals(expected = ScreenProblem.ConnectionEnded, actual = harness.problem())
            assertNull(actual = harness.session.pendingDocument.value)
        }
}

private fun TestScope.holdingPendingThatSendsLater(codec: MessageCodec = MessageCodec.json()): Harness {
    val harness = Harness(scope = this, codec = codec)
    harness.start(dispatcher = StandardTestDispatcher(scheduler = testScheduler))
    runCurrent()
    harness.accept()
    harness.deliverScreen(document = ASKING_DOCUMENT, revision = PENDING_REVISION, pending = true)
    return harness
}

private fun TestScope.shownBehindASlowSend(release: CompletableDeferred<Unit>): Harness {
    val harness = showingDocument(revision = SHOWN_REVISION)
    harness.connection.beforeSend = { release.await() }
    harness.handle(revision = SHOWN_REVISION, shown = true)
    harness.deliverScreen(document = ASKING_DOCUMENT, revision = PENDING_REVISION, pending = true)
    harness.report(revision = PENDING_REVISION, MEASUREMENT)
    harness.session.confirmPending(revision = PENDING_REVISION)
    harness.handle(revision = PENDING_REVISION, shown = true)
    return harness
}

private fun TestScope.shownWithAReportOverTheLimit(
    connections: MutableList<FakeConnection> = mutableListOf(FakeConnection()),
): Harness {
    val harness = Harness(scope = this, connections = connections)
    harness.start()
    runCurrent()
    harness.accept()
    harness.deliverScreen(document = ASKING_DOCUMENT, revision = PENDING_REVISION, pending = true)
    repeat(times = RATE_LIMIT_MESSAGES) { harness.report(revision = PENDING_REVISION, MEASUREMENT) }
    harness.report(revision = PENDING_REVISION, SETTLED_MEASUREMENT)
    harness.session.confirmPending(revision = PENDING_REVISION)
    harness.handle(revision = PENDING_REVISION, shown = true)
    return harness
}

private fun reportThenShown(measurement: Measurement) = listOf(
    ConsumerMessage.ComponentMeasured(revision = PENDING_REVISION, components = listOf(measurement)),
    ConsumerMessage.ScreenApplied(revision = PENDING_REVISION, shown = true),
)

/** Leaves out the screen request and the answer for the document shown first. */
private fun Harness.sentAfterTheShownAnswer() = connection.messagesAfterIntroduction().drop(n = 2)

private fun Harness.acknowledgements() =
    connection.messagesAfterIntroduction().filterIsInstance<ConsumerMessage.ScreenApplied>()

private class FakeReportFailingCodec(private val codec: MessageCodec = MessageCodec.json()) : MessageCodec by codec {
    override fun encode(message: ConsumerMessage): ByteArray {
        check(message !is ConsumerMessage.ComponentMeasured) { "The report failed to send" }
        return codec.encode(message = message)
    }
}
