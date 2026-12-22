@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ConsumerMessage.ComponentMeasured
import dev.tonholo.ssrcompose.core.message.ConsumerMessage.ScreenApplied
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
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
private const val SETTLE_MS = 300L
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
        val report = assertIs<ComponentMeasured>(value = sent.drop(n = 1).single())
        assertEquals(expected = listOf(UPDATED, FIRST), actual = report.components)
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
        val report = assertIs<ComponentMeasured>(value = sent.drop(n = WINDOW_CAPACITY).single())
        assertEquals(expected = listOf(UPDATED, FIRST), actual = report.components)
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

    @Test
    fun `given waiting measurements, when their revision is acknowledged, then the acknowledgement follows them`() =
        runTest {
            // Arrange
            val queue = ReportQueue(clock = testScheduler.timeSource)
            val sent = collectReports(queue = queue)
            queue.add(revision = PENDING, components = listOf(FIRST))

            // Act
            queue.acknowledge(revision = PENDING, shown = false)
            runCurrent()

            // Assert
            val expected = listOf(
                ComponentMeasured(revision = PENDING, components = listOf(FIRST)),
                ScreenApplied(revision = PENDING, shown = false),
            )
            assertEquals(expected = expected, actual = sent)
        }

    @Test
    fun `given a full window, when a revision is acknowledged, then the acknowledgement goes out at once`() =
        runTest {
            // Arrange
            val queue = ReportQueue(clock = testScheduler.timeSource)
            val sent = collectReports(queue = queue)
            repeat(times = WINDOW_CAPACITY) {
                queue.add(revision = PENDING, components = listOf(FIRST))
                runCurrent()
            }

            // Act
            queue.acknowledge(revision = PENDING, shown = true)
            runCurrent()

            // Assert
            assertEquals(expected = ScreenApplied(revision = PENDING, shown = true), actual = sent.last())
            assertEquals(expected = WINDOW_CAPACITY + 1, actual = sent.size)
        }

    @Test
    fun `given a full window, when an acknowledgement is sent, then it does not take a place in the window`() =
        runTest {
            // Arrange
            val queue = ReportQueue(clock = testScheduler.timeSource)
            val sent = collectReports(queue = queue)
            repeat(times = WINDOW_CAPACITY - 1) {
                queue.add(revision = PENDING, components = listOf(FIRST))
                runCurrent()
            }
            queue.acknowledge(revision = PENDING, shown = false)
            runCurrent()

            // Act
            queue.add(revision = PENDING, components = listOf(SECOND))
            runCurrent()

            // Assert
            val expected = ComponentMeasured(revision = PENDING, components = listOf(SECOND))
            assertEquals(expected = expected, actual = sent.last())
        }

    @Test
    fun `given a full window, when an acknowledgement waits behind a report, then both go out as the window opens`() =
        runTest {
            // Arrange
            val queue = ReportQueue(clock = testScheduler.timeSource)
            val sent = collectReports(queue = queue)
            repeat(times = WINDOW_CAPACITY) {
                queue.add(revision = PENDING, components = listOf(FIRST))
                runCurrent()
            }

            // Act
            queue.add(revision = PENDING, components = listOf(SECOND))
            queue.acknowledge(revision = PENDING, shown = false)
            advanceTimeBy(delayTimeMillis = WINDOW_MS - 1)
            val beforeOpening = sent.size
            advanceTimeBy(delayTimeMillis = 1)
            runCurrent()

            // Assert
            assertEquals(expected = WINDOW_CAPACITY, actual = beforeOpening)
            val expected = listOf(
                ComponentMeasured(revision = PENDING, components = listOf(SECOND)),
                ScreenApplied(revision = PENDING, shown = false),
            )
            assertEquals(expected = expected, actual = sent.drop(n = WINDOW_CAPACITY))
        }

    @Test
    fun `given two acknowledgements before one is sent, when it is sent, then only the latest goes out`() = runTest {
        // Arrange
        val queue = ReportQueue(clock = testScheduler.timeSource)
        queue.acknowledge(revision = SHOWN, shown = true)
        queue.acknowledge(revision = PENDING, shown = false)

        // Act
        val sent = collectReports(queue = queue)
        runCurrent()

        // Assert
        assertEquals(expected = listOf(ScreenApplied(revision = PENDING, shown = false)), actual = sent)
    }

    @Test
    fun `given an acknowledgement waiting, when the queue is cleared, then it is never sent`() = runTest {
        // Arrange
        val queue = ReportQueue(clock = testScheduler.timeSource)
        queue.acknowledge(revision = PENDING, shown = false)

        // Act
        queue.clear()
        val sent = collectReports(queue = queue)
        runCurrent()

        // Assert
        assertEquals(expected = emptyList(), actual = sent)
    }

    @Test
    fun `given a waiting report with no answer behind it, when a problem replaces the screen, then it is dropped`() =
        runTest {
            // Arrange
            val queue = ReportQueue(clock = testScheduler.timeSource)
            queue.add(revision = PENDING, components = listOf(FIRST))

            // Act
            queue.clearKeepingAcknowledgement()
            val sent = collectReports(queue = queue)
            runCurrent()

            // Assert
            assertEquals(expected = emptyList(), actual = sent)
        }

    @Test
    fun `given an acknowledgement waiting, when the wait for sent messages starts, then it ends once it is sent`() =
        runTest {
            // Arrange
            val queue = ReportQueue(clock = testScheduler.timeSource)
            queue.acknowledge(revision = PENDING, shown = false)
            var awaited = false
            backgroundScope.launch {
                queue.awaitSent()
                awaited = true
            }
            runCurrent()
            val beforeSending = awaited

            // Act
            collectReports(queue = queue)
            runCurrent()

            // Assert
            assertEquals(expected = false, actual = beforeSending)
            assertEquals(expected = true, actual = awaited)
        }

    @Test
    fun `given reports coming during slow sends, when acknowledged, then it follows the waiting ones`() =
        runTest {
            // Arrange
            val queue = ReportQueue(clock = testScheduler.timeSource)
            val sent = collectReports(queue = queue, sendMillis = SLOW_SEND_MS)
            var latestHeight = 0f
            backgroundScope.launch {
                while (true) {
                    queue.add(revision = PENDING, components = listOf(FIRST.copy(height = latestHeight++)))
                    delay(timeMillis = FRAME_MS)
                }
            }
            advanceTimeBy(delayTimeMillis = SLOW_SEND_MS + FRAME_MS)
            val heightWaitingAtAcknowledgement = latestHeight - 1

            // Act
            queue.acknowledge(revision = PENDING, shown = false)
            advanceTimeBy(delayTimeMillis = SETTLE_MS)

            // Assert
            val acknowledgement = ScreenApplied(revision = PENDING, shown = false)
            val before = sent.takeWhile { message -> message != acknowledgement }
            assertEquals(expected = true, actual = acknowledgement in sent)
            assertEquals(expected = true, actual = before.reportedHeights().max() >= heightWaitingAtAcknowledgement)
        }

    @Test
    fun `given a report added after an acknowledgement and sent before it, when the wait starts, then it ends`() =
        runTest {
            // Arrange
            val queue = ReportQueue(clock = testScheduler.timeSource)
            collectReports(queue = queue, sendMillis = SLOW_SEND_MS)
            queue.add(revision = PENDING, components = listOf(FIRST))
            runCurrent()
            queue.add(revision = PENDING, components = listOf(SECOND))
            queue.acknowledge(revision = PENDING, shown = false)
            queue.add(revision = PENDING, components = listOf(UPDATED))
            var awaited = false
            backgroundScope.launch {
                queue.awaitSent()
                awaited = true
            }

            // Act
            advanceTimeBy(delayTimeMillis = SETTLE_MS)

            // Assert
            assertEquals(expected = true, actual = awaited)
        }

    @Test
    fun `given a waiting report, when the queue is cleared, then the wait for it ends`() = runTest {
        // Arrange
        val queue = ReportQueue(clock = testScheduler.timeSource)
        queue.add(revision = PENDING, components = listOf(FIRST))
        var awaited = false
        backgroundScope.launch {
            queue.awaitSent()
            awaited = true
        }
        runCurrent()
        val beforeClearing = awaited

        // Act
        queue.clear()
        runCurrent()

        // Assert
        assertEquals(expected = false, actual = beforeClearing)
        assertEquals(expected = true, actual = awaited)
    }

    @Test
    fun `given a report being sent, when its send fails, then the wait for it ends`() = runTest {
        // Arrange
        val queue = ReportQueue(clock = testScheduler.timeSource)
        val gate = CompletableDeferred<Unit>()
        backgroundScope.launch {
            try {
                queue.sendPaced(
                    isPending = { true },
                    isCurrent = { true },
                    send = {
                        gate.await()
                        throw IllegalStateException("send failed")
                    },
                )
            } catch (_: IllegalStateException) {
            }
        }
        queue.add(revision = PENDING, components = listOf(FIRST))
        var awaited = false
        backgroundScope.launch {
            queue.awaitSent()
            awaited = true
        }
        runCurrent()
        val beforeFailing = awaited

        // Act
        gate.complete(value = Unit)
        runCurrent()

        // Assert
        assertEquals(expected = false, actual = beforeFailing)
        assertEquals(expected = true, actual = awaited)
    }

    @Test
    fun `given a size added after confirming, when the rest is sent, then the wait still covers that size`() =
        runTest {
            // Arrange
            val queue = ReportQueue(clock = testScheduler.timeSource)
            queue.add(revision = SHOWN, components = listOf(FIRST))
            queue.confirmWaiting(revision = SHOWN)
            queue.add(revision = SHOWN, components = listOf(SECOND))
            var awaited = false
            backgroundScope.launch {
                queue.awaitSent()
                awaited = true
            }

            // Act
            collectReports(queue = queue)
            runCurrent()
            val afterTheFirstGroup = awaited
            queue.acknowledge(revision = SHOWN, shown = true)
            runCurrent()
            val afterTheAcknowledgement = awaited
            advanceTimeBy(delayTimeMillis = SHOWN_INTERVAL_MS)
            runCurrent()

            // Assert
            assertEquals(expected = false, actual = afterTheFirstGroup)
            assertEquals(expected = false, actual = afterTheAcknowledgement)
            assertEquals(expected = true, actual = awaited)
        }

    @Test
    fun `given the first group sent, when a problem drops the later one, then the wait covers the acknowledgement`() =
        runTest {
            // Arrange
            val queue = ReportQueue(clock = testScheduler.timeSource)
            queue.add(revision = PENDING, components = listOf(FIRST))
            queue.confirmWaiting(revision = PENDING)
            val sent = collectReports(queue = queue, sendMillis = SLOW_SEND_MS)
            advanceTimeBy(delayTimeMillis = SLOW_SEND_MS)
            runCurrent()
            queue.add(revision = PENDING, components = listOf(SECOND))
            queue.acknowledge(revision = PENDING, shown = true)
            var awaited = false
            backgroundScope.launch {
                queue.awaitSent()
                awaited = true
            }

            // Act
            queue.clearKeepingAcknowledgement()
            runCurrent()
            val whileTheAcknowledgementIsSent = awaited
            advanceTimeBy(delayTimeMillis = SETTLE_MS)

            // Assert
            assertEquals(expected = false, actual = whileTheAcknowledgementIsSent)
            assertEquals(expected = true, actual = awaited)
            val expected = listOf(
                ComponentMeasured(revision = PENDING, components = listOf(FIRST)),
                ScreenApplied(revision = PENDING, shown = true),
            )
            assertEquals(expected = expected, actual = sent)
        }
}

private fun TestScope.collectReports(
    queue: ReportQueue,
    isCurrent: (Long) -> Boolean = { true },
    sendMillis: Long = 0,
): List<ConsumerMessage> {
    val sent = mutableListOf<ConsumerMessage>()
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

private fun List<ConsumerMessage>.reportedHeights(): List<Float> =
    filterIsInstance<ComponentMeasured>().flatMap { report -> report.components.map { it.height } }
