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
private const val GAP_WITHIN_INTERVAL_MS = 10L
private const val REPORTS_IN_A_SECOND = 25
private const val REPORT_SPACING_MS = 1_000L / REPORTS_IN_A_SECOND
private const val MAX_MESSAGES_IN_A_SECOND = 20
private const val FOREIGN_CANCELLATION = "The connection gave up"
private val MEASUREMENT = Measurement(id = COMPONENT_ID, width = 100f, height = 40f)
private val SECOND_MEASUREMENT = Measurement(id = 5, width = 80f, height = 20f)
private val THIRD_MEASUREMENT = Measurement(id = 7, width = 60f, height = 30f)
private val SECOND_MEASUREMENT_AGAIN = Measurement(id = 5, width = 80f, height = 24f)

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
    fun `given a report just sent, when three more arrive within 50 ms, then they go out as one ComponentMeasured`() =
        runTest {
            // Arrange
            val harness = holdingPending(revision = PENDING_REVISION)
            harness.report(revision = PENDING_REVISION, MEASUREMENT)

            // Act
            harness.report(revision = PENDING_REVISION, SECOND_MEASUREMENT)
            advance(milliseconds = GAP_WITHIN_INTERVAL_MS)
            harness.report(revision = PENDING_REVISION, THIRD_MEASUREMENT)
            advance(milliseconds = GAP_WITHIN_INTERVAL_MS)
            harness.report(revision = PENDING_REVISION, SECOND_MEASUREMENT_AGAIN)
            advance(milliseconds = REPORT_INTERVAL_MS - 2 * GAP_WITHIN_INTERVAL_MS)

            // Assert
            val merged = ConsumerMessage.ComponentMeasured(
                revision = PENDING_REVISION,
                components = listOf(SECOND_MEASUREMENT_AGAIN, THIRD_MEASUREMENT),
            )
            val afterTheFirst = harness.reportsSent().drop(n = 1).map { report -> report.sortedById() }
            assertEquals(expected = listOf(merged), actual = afterTheFirst)
        }

    @Test
    fun `given 25 reports spread over a second, when they are sent, then at most 20 messages go out in it`() = runTest {
        // Arrange
        val harness = holdingPending(revision = PENDING_REVISION)
        val sizes = List(size = REPORTS_IN_A_SECOND) { index -> MEASUREMENT.copy(height = index.toFloat()) }

        // Act
        harness.report(revision = PENDING_REVISION, sizes.first())
        sizes.drop(n = 1).forEach { size ->
            advance(milliseconds = REPORT_SPACING_MS)
            harness.report(revision = PENDING_REVISION, size)
        }
        advance(milliseconds = REPORT_SPACING_MS - 1)
        val sentInTheSecond = harness.reportsSent().size
        advance(milliseconds = REPORT_INTERVAL_MS)

        // Assert
        assertTrue(actual = sentInTheSecond <= MAX_MESSAGES_IN_A_SECOND, message = "Sent $sentInTheSecond messages")
        assertEquals(expected = listOf(sizes.last()), actual = harness.reportsSent().last().components)
    }

    @Test
    fun `given a report waiting to be sent, when a newer revision arrives, then the waiting one is never sent`() =
        runTest {
            // Arrange
            val harness = holdingPending(revision = PENDING_REVISION)
            harness.report(revision = PENDING_REVISION, MEASUREMENT)
            harness.report(revision = PENDING_REVISION, SECOND_MEASUREMENT)

            // Act
            harness.deliverScreen(revision = NEWER_REVISION, pending = true)
            harness.report(revision = NEWER_REVISION, THIRD_MEASUREMENT)
            advance(milliseconds = REPORT_INTERVAL_MS)

            // Assert
            val newer = ConsumerMessage.ComponentMeasured(
                revision = NEWER_REVISION,
                components = listOf(THIRD_MEASUREMENT),
            )
            assertEquals(expected = listOf(newer), actual = harness.reportsSent().drop(n = 1))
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
    fun `given a waiting report, when its revision is no longer the latest, then no empty message goes out`() =
        runTest {
            // Arrange
            val harness = holdingPending(revision = PENDING_REVISION)
            harness.report(revision = PENDING_REVISION, MEASUREMENT)
            harness.report(revision = PENDING_REVISION, SECOND_MEASUREMENT)

            // Act
            harness.deliverScreen(revision = NEWER_REVISION)
            advance(milliseconds = REPORT_INTERVAL_MS)

            // Assert
            val first = ConsumerMessage.ComponentMeasured(revision = PENDING_REVISION, components = listOf(MEASUREMENT))
            assertEquals(expected = listOf(first), actual = harness.reportsSent())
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
            harness.deliverScreen(revision = PENDING_REVISION, pending = true)
            harness.report(revision = PENDING_REVISION, MEASUREMENT)
            harness.report(revision = PENDING_REVISION, SECOND_MEASUREMENT)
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
            assertEquals(expected = listOf(own), actual = harness.reportsSent(on = second))
        }
}

private fun ConsumerMessage.ComponentMeasured.sortedById() = copy(components = components.sortedBy(Measurement::id))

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
