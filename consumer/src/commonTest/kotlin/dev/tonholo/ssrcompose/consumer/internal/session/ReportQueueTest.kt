@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.message.ConsumerMessage.ComponentMeasured
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val SHOWN = 1L
private const val PENDING = 2L
private const val FRAME_MS = 16L
private const val SHOWN_INTERVAL_MS = 50L
private const val WINDOW_MS = 1_000L
private const val WINDOW_CAPACITY = 20
private const val SLOW_SEND_MS = 60L
private val FIRST = Measurement(id = 1, width = 100f, height = 40f)
private val SECOND = Measurement(id = 2, width = 80f, height = 20f)
private val UPDATED = SECOND.copy(height = 24f)

class ReportQueueTest {
    @Test
    fun `given a shown wait, when measurements change, then the next report holds the latest values`() = runTest {
        // Arrange
        val queue = ReportQueue(clock = testScheduler.timeSource)
        val sent = collectReports(queue = queue)
        queue.add(revision = SHOWN, components = listOf(FIRST))
        runCurrent()

        // Act
        queue.add(revision = SHOWN, components = listOf(SECOND))
        runCurrent()
        advanceTimeBy(delayTimeMillis = FRAME_MS)
        queue.add(revision = SHOWN, components = listOf(UPDATED, FIRST))
        advanceTimeBy(delayTimeMillis = SHOWN_INTERVAL_MS - FRAME_MS)
        runCurrent()

        // Assert
        assertEquals(expected = listOf(UPDATED, FIRST), actual = sent.drop(n = 1).single().components)
    }

    @Test
    fun `given a full window, when measurements change, then one merged report goes out as it opens`() = runTest {
        // Arrange
        val queue = ReportQueue(clock = testScheduler.timeSource)
        val sent = collectReports(queue = queue)
        repeat(times = WINDOW_CAPACITY) {
            queue.add(revision = PENDING, components = listOf(FIRST))
            runCurrent()
        }

        // Act
        queue.add(revision = PENDING, components = listOf(SECOND))
        runCurrent()
        advanceTimeBy(delayTimeMillis = FRAME_MS)
        queue.add(revision = PENDING, components = listOf(UPDATED, FIRST))
        advanceTimeBy(delayTimeMillis = WINDOW_MS - FRAME_MS - 1)
        val beforeOpening = sent.size
        advanceTimeBy(delayTimeMillis = 1)
        runCurrent()

        // Assert
        assertEquals(expected = WINDOW_CAPACITY, actual = beforeOpening)
        assertEquals(expected = listOf(UPDATED, FIRST), actual = sent.drop(n = WINDOW_CAPACITY).single().components)
    }

    @Test
    fun `given a shown wait, when a pending answer arrives, then it goes out immediately`() = runTest {
        // Arrange
        var current = SHOWN
        val queue = ReportQueue(clock = testScheduler.timeSource)
        val sent = collectReports(queue = queue, isCurrent = { it == current })
        queue.add(revision = SHOWN, components = listOf(FIRST))
        runCurrent()
        queue.add(revision = SHOWN, components = listOf(SECOND))
        runCurrent()
        advanceTimeBy(delayTimeMillis = FRAME_MS)

        // Act
        current = PENDING
        queue.clear()
        queue.add(revision = PENDING, components = listOf(UPDATED))
        runCurrent()

        // Assert
        val pending = ComponentMeasured(revision = PENDING, components = listOf(UPDATED))
        assertEquals(expected = listOf(pending), actual = sent.drop(n = 1))
    }

    @Test
    fun `given waiting measurements, when a new revision is added, then only its measurements go out`() = runTest {
        // Arrange
        val queue = ReportQueue(clock = testScheduler.timeSource)
        val sent = collectReports(queue = queue)
        queue.add(revision = SHOWN, components = listOf(FIRST))

        // Act
        queue.add(revision = PENDING, components = listOf(SECOND))
        runCurrent()

        // Assert
        val pending = ComponentMeasured(revision = PENDING, components = listOf(SECOND))
        assertEquals(expected = listOf(pending), actual = sent)
    }

    @Test
    fun `given a slow send, when the next shown report waits, then the gap starts when the send ends`() = runTest {
        // Arrange
        val queue = ReportQueue(clock = testScheduler.timeSource)
        val sent = collectReports(queue = queue, sendMillis = SLOW_SEND_MS)
        queue.add(revision = SHOWN, components = listOf(FIRST))
        runCurrent()

        // Act
        queue.add(revision = SHOWN, components = listOf(SECOND))
        advanceTimeBy(delayTimeMillis = SLOW_SEND_MS + SHOWN_INTERVAL_MS - 1)
        val beforeGap = sent.size
        advanceTimeBy(delayTimeMillis = 1)
        runCurrent()

        // Assert
        assertEquals(expected = 1, actual = beforeGap)
        assertEquals(expected = 2, actual = sent.size)
    }
}

private fun TestScope.collectReports(
    queue: ReportQueue,
    isCurrent: (Long) -> Boolean = { true },
    sendMillis: Long = 0,
): List<ComponentMeasured> {
    val sent = mutableListOf<ComponentMeasured>()
    backgroundScope.launch {
        queue.sendPaced(
            isPending = { it == PENDING },
            isCurrent = isCurrent,
            send = { report ->
                sent.add(report)
                delay(timeMillis = sendMillis)
            },
        )
    }
    return sent
}
