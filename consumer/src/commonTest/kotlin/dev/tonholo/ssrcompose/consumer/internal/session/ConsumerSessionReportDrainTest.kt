@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.core.document.Measurement
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val PENDING_REVISION = 4L
private const val NEXT_REVISION = 5L
private const val SEND_TIME_MS = 60L
private const val ANIMATION_FRAME_MS = 16L
private const val SETTLE_MS = 300L
private val MEASUREMENT = Measurement(id = COMPONENT_ID, width = 100f, height = 40f)

class ConsumerSessionReportDrainTest {
    @Test
    fun `given a component reporting during slow sends, when its frame is not shown, then the next frame is taken`() =
        runTest {
            // Arrange
            val harness = holdingPending(revision = PENDING_REVISION)
            harness.connection.beforeSend = { delay(timeMillis = SEND_TIME_MS) }
            backgroundScope.launch {
                var height = 0f
                while (true) {
                    harness.session.reportMeasurements(
                        revision = PENDING_REVISION,
                        components = listOf(MEASUREMENT.copy(height = height++)),
                    )
                    delay(timeMillis = ANIMATION_FRAME_MS)
                }
            }
            advance(milliseconds = SEND_TIME_MS)
            harness.offerScreen(revision = NEXT_REVISION)

            // Act
            harness.handle(revision = PENDING_REVISION, shown = false)
            advance(milliseconds = SETTLE_MS)

            // Assert
            assertEquals(expected = NEXT_REVISION, actual = harness.showing().revision)
        }

    @Test
    fun `given a report send in flight, when a problem replaces the not shown frame, then the next frame is taken`() =
        runTest {
            // Arrange
            val harness = holdingPending(revision = PENDING_REVISION)
            val sendReleased = CompletableDeferred<Unit>()
            harness.connection.beforeSend = { sendReleased.await() }
            harness.report(revision = PENDING_REVISION, MEASUREMENT)
            harness.offerScreen(revision = NEXT_REVISION)
            harness.handle(revision = PENDING_REVISION, shown = false)

            // Act
            harness.session.reportMismatch(revision = PENDING_REVISION, component = COMPONENT)
            runCurrent()

            // Assert
            assertEquals(expected = NEXT_REVISION, actual = harness.showing().revision)
        }
}
