@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val FIRST_REVISION = 1L
private const val SECOND_REVISION = 2L
private const val THIRD_REVISION = 3L
private const val PENDING_REVISION = 4L
private const val NEXT_REVISION = 5L
private const val REPORT_GAP_MS = 50L
private const val HELD_HEIGHT = 99f
private val MEASUREMENT = Measurement(id = COMPONENT_ID, width = 100f, height = 40f)

class ConsumerSessionOneFrameTest {
    @Test
    fun `given three frames offered at once, when each is handled, then they are taken one by one`() = runTest {
        // Arrange
        val harness = acceptedHarness()
        harness.offerScreen(revision = FIRST_REVISION)
        harness.offerScreen(revision = SECOND_REVISION)
        harness.offerScreen(revision = THIRD_REVISION)

        // Act
        runCurrent()
        val first = harness.showing().revision
        harness.handle(revision = FIRST_REVISION, shown = true)
        val second = harness.showing().revision
        harness.handle(revision = SECOND_REVISION, shown = true)
        val third = harness.showing().revision

        // Assert
        val expected = listOf(FIRST_REVISION, SECOND_REVISION, THIRD_REVISION)
        assertEquals(expected = expected, actual = listOf(first, second, third))
    }

    @Test
    fun `given a pending document and a second one waiting, when the first is measured, then its report is sent`() =
        runTest {
            // Arrange
            val harness = holdingPending(revision = PENDING_REVISION)
            harness.offerScreen(revision = NEXT_REVISION, pending = true)
            runCurrent()

            // Act
            harness.report(revision = PENDING_REVISION, MEASUREMENT)
            harness.handle(revision = PENDING_REVISION, shown = false)

            // Assert
            val expected = ConsumerMessage.ComponentMeasured(
                revision = PENDING_REVISION,
                components = listOf(MEASUREMENT),
            )
            assertEquals(expected = listOf(expected), actual = harness.reportsSent())
            assertEquals(expected = NEXT_REVISION, actual = harness.session.pendingDocument.value?.revision)
        }

    @Test
    fun `given a pending report held back by the rate limit, when it is handled, then the next frame waits for it`() =
        runTest {
            // Arrange
            val harness = holdingPending(revision = PENDING_REVISION)
            repeat(times = RATE_LIMIT_MESSAGES + 1) { harness.report(revision = PENDING_REVISION, MEASUREMENT) }
            harness.offerScreen(revision = NEXT_REVISION)
            runCurrent()

            // Act
            harness.handle(revision = PENDING_REVISION, shown = false)
            val pendingWhileWaiting = harness.session.pendingDocument.value?.revision
            advance(milliseconds = RATE_LIMIT_WINDOW_MS)

            // Assert
            assertEquals(expected = PENDING_REVISION, actual = pendingWhileWaiting)
            assertEquals(expected = RATE_LIMIT_MESSAGES + 1, actual = harness.reportsSent().size)
            assertEquals(expected = NEXT_REVISION, actual = harness.showing().revision)
        }

    @Test
    fun `given a shown document and a second one waiting, when a problem replaces the first, then the next is taken`() =
        runTest {
            // Arrange
            val harness = showingDocument(revision = FIRST_REVISION)
            harness.offerScreen(revision = SECOND_REVISION)
            runCurrent()

            // Act
            harness.session.reportMismatch(revision = FIRST_REVISION, component = COMPONENT)
            runCurrent()

            // Assert
            assertEquals(expected = SECOND_REVISION, actual = harness.showing().revision)
        }

    @Test
    fun `given a held report of a shown frame, when the next frame arrives, then the old report is never sent`() =
        runTest {
            // Arrange
            val harness = showingDocument(revision = FIRST_REVISION)
            repeat(times = RATE_LIMIT_MESSAGES) { index ->
                if (index > 0) advance(milliseconds = REPORT_GAP_MS)
                harness.report(revision = FIRST_REVISION, MEASUREMENT.copy(height = index.toFloat()))
            }
            harness.report(revision = FIRST_REVISION, MEASUREMENT.copy(height = HELD_HEIGHT))
            harness.handle(revision = FIRST_REVISION, shown = true)

            // Act
            harness.deliverScreen(revision = SECOND_REVISION)
            advance(milliseconds = RATE_LIMIT_WINDOW_MS)

            // Assert
            assertEquals(expected = RATE_LIMIT_MESSAGES, actual = harness.reportsSent().size)
            assertEquals(expected = SECOND_REVISION, actual = harness.showing().revision)
        }
}
