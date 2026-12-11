package dev.tonholo.ssrcompose.samples.app.harness

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

private const val NANOS_PER_MILLI = 1_000_000L
private const val SLOW_SENT_MILLIS = 0L
private const val SLOW_RECEIVED_MILLIS = 100L
private const val SLOW_SERVER_MILLIS = 1_000L
private const val QUICK_SENT_MILLIS = 200L
private const val QUICK_RECEIVED_MILLIS = 210L
private const val QUICK_SERVER_MILLIS = 1_205L
private const val QUICK_MIDPOINT_MILLIS = 205L

class ClockOffsetTest {
    @Test
    fun `given pings with different round trips, when estimating, then the quickest round trip decides`() {
        // Arrange
        val slow = ping(
            sentMillis = SLOW_SENT_MILLIS,
            receivedMillis = SLOW_RECEIVED_MILLIS,
            serverMillis = SLOW_SERVER_MILLIS,
        )
        val quick = ping(
            sentMillis = QUICK_SENT_MILLIS,
            receivedMillis = QUICK_RECEIVED_MILLIS,
            serverMillis = QUICK_SERVER_MILLIS,
        )

        // Act
        val offset = estimateClockOffset(samples = listOf(slow, quick))

        // Assert
        assertEquals(
            expected = QUICK_SERVER_MILLIS.toDouble(),
            actual = offset.serverMillisAt(nanos = QUICK_MIDPOINT_MILLIS * NANOS_PER_MILLI),
        )
    }

    @Test
    fun `given no pings, when estimating, then it fails loudly`() {
        // Arrange
        val samples = emptyList<ClockSample>()

        // Act and assert
        assertFailsWith<IllegalArgumentException> { estimateClockOffset(samples = samples) }
    }

    private fun ping(sentMillis: Long, receivedMillis: Long, serverMillis: Long) = ClockSample(
        sentNanos = sentMillis * NANOS_PER_MILLI,
        receivedNanos = receivedMillis * NANOS_PER_MILLI,
        serverMillis = serverMillis,
    )
}
