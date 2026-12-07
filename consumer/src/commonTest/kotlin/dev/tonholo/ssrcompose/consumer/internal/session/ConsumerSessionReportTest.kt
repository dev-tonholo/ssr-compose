@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.consumer.ScreenProblem
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val SHOWN_REVISION = 3L
private const val PENDING_REVISION = 4L
private const val NEWER_REVISION = 5L
private const val REPORT_INTERVAL_MS = 50L
private const val PENDING_REPORT_GAP_MS = 5L
private const val PENDING_REPORT_WINDOW_MS = 1_000L
private const val REPORTS_IN_A_SECOND = 25
private const val MAX_MESSAGES_IN_A_SECOND = 20
private const val FOREIGN_CANCELLATION = "The connection gave up"
private val MEASUREMENT = Measurement(id = COMPONENT_ID, width = 100f, height = 40f)
private val SECOND_MEASUREMENT = Measurement(id = 5, width = 80f, height = 20f)
private val THIRD_MEASUREMENT = Measurement(id = 7, width = 60f, height = 30f)

class ConsumerSessionReportTest {
    @Test
    fun `given a pending document, when a component of it is reported, then ComponentMeasured is sent`() = runTest {
        // Arrange
        val harness = holdingPending(revision = PENDING_REVISION)

        // Act
        harness.report(revision = PENDING_REVISION, MEASUREMENT)

        // Assert
        val expected = ConsumerMessage.ComponentMeasured(revision = PENDING_REVISION, components = listOf(MEASUREMENT))
        assertEquals(expected = listOf(expected), actual = harness.reportsSent())
    }

    @Test
    fun `given a pending document, when a report send is cancelled, then the connection ended`() = runTest {
        // Arrange
        val harness = holdingPending(revision = PENDING_REVISION)
        harness.connection.sendFailure = CancellationException(FOREIGN_CANCELLATION)

        // Act
        harness.report(revision = PENDING_REVISION, MEASUREMENT)

        // Assert
        assertEquals(expected = ScreenProblem.ConnectionEnded, actual = harness.problem())
    }

    @Test
    fun `given a busy decoding context, when a component is reported, then the report waits for it`() = runTest {
        // Arrange
        val decoding = HeldDispatcher()
        val harness = Harness(scope = this, decodingContext = decoding)
        harness.start()
        runCurrent()
        harness.accept()
        harness.deliverScreen(revision = PENDING_REVISION, pending = true)
        decoding.hold()

        // Act
        harness.report(revision = PENDING_REVISION, MEASUREMENT)
        val sentWhileBusy = harness.reportsSent()
        decoding.release()
        runCurrent()

        // Assert
        assertEquals(expected = emptyList(), actual = sentWhileBusy)
        val expected = ConsumerMessage.ComponentMeasured(revision = PENDING_REVISION, components = listOf(MEASUREMENT))
        assertEquals(expected = listOf(expected), actual = harness.reportsSent())
    }

    @Test
    fun `given a pending update, when the older shown revision is reported, then nothing is sent`() = runTest {
        // Arrange
        val harness = showingDocument(revision = SHOWN_REVISION)
        harness.deliverScreen(revision = PENDING_REVISION, pending = true)

        // Act
        harness.report(revision = SHOWN_REVISION, MEASUREMENT)

        // Assert
        assertEquals(expected = emptyList(), actual = harness.reportsSent())
    }

    @Test
    fun `given a pending document, when three answers arrive 5 ms apart, then each goes out at once`() =
        runTest {
            // Arrange
            val harness = holdingPending(revision = PENDING_REVISION)
            val answers = listOf(MEASUREMENT, SECOND_MEASUREMENT, THIRD_MEASUREMENT)

            // Act
            answers.forEach { measurement ->
                harness.report(revision = PENDING_REVISION, measurement)
                advance(milliseconds = PENDING_REPORT_GAP_MS)
            }

            // Assert
            val expected = answers.map { measurement ->
                ConsumerMessage.ComponentMeasured(revision = PENDING_REVISION, components = listOf(measurement))
            }
            assertEquals(expected = expected, actual = harness.reportsSent())
        }

    @Test
    fun `given 25 pending answers in one second, when they are sent, then 20 messages go out`() = runTest {
        // Arrange
        val harness = holdingPending(revision = PENDING_REVISION)
        val sizes = List(size = REPORTS_IN_A_SECOND) { index -> MEASUREMENT.copy(height = index.toFloat()) }

        // Act
        harness.report(revision = PENDING_REVISION, sizes.first())
        sizes.drop(n = 1).forEach { size ->
            advance(milliseconds = PENDING_REPORT_GAP_MS)
            harness.report(revision = PENDING_REVISION, size)
        }
        advance(milliseconds = PENDING_REPORT_WINDOW_MS - (REPORTS_IN_A_SECOND - 1) * PENDING_REPORT_GAP_MS - 1)
        val sentInTheSecond = harness.reportsSent().size

        // Assert
        assertEquals(expected = MAX_MESSAGES_IN_A_SECOND, actual = sentInTheSecond)
    }

    @Test
    fun `given a shown document, when another answer arrives within 50 ms, then it waits 50 ms`() = runTest {
        // Arrange
        val harness = showingDocument(revision = SHOWN_REVISION)
        harness.report(revision = SHOWN_REVISION, MEASUREMENT)

        // Act
        advance(milliseconds = PENDING_REPORT_GAP_MS)
        harness.report(revision = SHOWN_REVISION, SECOND_MEASUREMENT)
        advance(milliseconds = REPORT_INTERVAL_MS - PENDING_REPORT_GAP_MS - 1)
        val sentBeforeInterval = harness.reportsSent().size
        advance(milliseconds = 1)

        // Assert
        assertEquals(expected = 1, actual = sentBeforeInterval)
        assertEquals(expected = 2, actual = harness.reportsSent().size)
    }

    @Test
    fun `given a report waiting to be sent, when a newer revision arrives, then the waiting one is never sent`() =
        runTest {
            // Arrange
            val harness = holdingPending(revision = PENDING_REVISION)
            repeat(times = MAX_MESSAGES_IN_A_SECOND + 1) {
                harness.report(revision = PENDING_REVISION, MEASUREMENT)
            }

            // Act
            harness.deliverScreen(revision = NEWER_REVISION, pending = true)
            harness.report(revision = NEWER_REVISION, THIRD_MEASUREMENT)
            advance(milliseconds = PENDING_REPORT_WINDOW_MS)

            // Assert
            val newer = ConsumerMessage.ComponentMeasured(
                revision = NEWER_REVISION,
                components = listOf(THIRD_MEASUREMENT),
            )
            assertEquals(expected = newer, actual = harness.reportsSent().last())
            assertEquals(expected = MAX_MESSAGES_IN_A_SECOND, actual = harness.reportsSent().size - 1)
        }

    @Test
    fun `given a shown document and nothing pending, when it is reported, then ComponentMeasured is sent`() = runTest {
        // Arrange
        val harness = showingDocument(revision = SHOWN_REVISION)

        // Act
        harness.report(revision = SHOWN_REVISION, MEASUREMENT)

        // Assert
        val expected = ConsumerMessage.ComponentMeasured(revision = SHOWN_REVISION, components = listOf(MEASUREMENT))
        assertEquals(expected = listOf(expected), actual = harness.reportsSent())
    }

    @Test
    fun `given an unavailable screen, when the revision shown before it is reported, then nothing is sent`() = runTest {
        // Arrange
        val harness = showingDocument(revision = SHOWN_REVISION)
        harness.deliverUnavailable()

        // Act
        harness.report(revision = SHOWN_REVISION, MEASUREMENT)

        // Assert
        assertEquals(expected = emptyList(), actual = harness.reportsSent())
    }

    @Test
    fun `given a rate limited report, when its revision is no longer latest, then it is not sent`() =
        runTest {
            // Arrange
            val harness = holdingPending(revision = PENDING_REVISION)
            repeat(times = MAX_MESSAGES_IN_A_SECOND + 1) {
                harness.report(revision = PENDING_REVISION, MEASUREMENT)
            }

            // Act
            harness.deliverScreen(revision = NEWER_REVISION)
            advance(milliseconds = PENDING_REPORT_WINDOW_MS)

            // Assert
            assertEquals(expected = MAX_MESSAGES_IN_A_SECOND, actual = harness.reportsSent().size)
            assertTrue(actual = harness.reportsSent().all { message -> message.revision == PENDING_REVISION })
        }

    @Test
    fun `given a report left waiting, when a new conversation reuses its revision, then it is never sent there`() =
        runTest {
            // Arrange
            val second = FakeConnection()
            val harness = Harness(scope = this, connections = mutableListOf(FakeConnection(), second))
            harness.start()
            runCurrent()
            harness.accept()
            harness.deliverScreen(revision = PENDING_REVISION)
            harness.report(revision = PENDING_REVISION, MEASUREMENT)
            harness.report(revision = PENDING_REVISION, SECOND_MEASUREMENT)
            val beforeEnd = harness.reportsSent().size
            harness.connection.end()
            runCurrent()

            // Act
            harness.session.retry()
            runCurrent()
            second.deliver(message = ACCEPTED)
            runCurrent()
            harness.deliverScreen(revision = PENDING_REVISION, pending = true, on = second)
            harness.report(revision = PENDING_REVISION, THIRD_MEASUREMENT)
            advance(milliseconds = REPORT_INTERVAL_MS)

            // Assert
            val own = ConsumerMessage.ComponentMeasured(
                revision = PENDING_REVISION,
                components = listOf(THIRD_MEASUREMENT),
            )
            assertEquals(expected = 1, actual = beforeEnd)
            assertEquals(expected = listOf(own), actual = harness.reportsSent(on = second))
        }
}

private fun TestScope.advance(milliseconds: Long) {
    advanceTimeBy(delayTimeMillis = milliseconds)
    runCurrent()
}

private fun Harness.report(revision: Long, vararg components: Measurement) {
    session.reportMeasurements(revision = revision, components = components.toList())
    scope.runCurrent()
}

private fun Harness.reportsSent(on: FakeConnection = connection): List<ConsumerMessage.ComponentMeasured> =
    on.messagesAfterIntroduction().filterIsInstance<ConsumerMessage.ComponentMeasured>()
