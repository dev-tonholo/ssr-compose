@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.session

import androidx.compose.runtime.snapshots.Snapshot
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.Viewport
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ConsumerMessage.ComponentMeasured
import dev.tonholo.ssrcompose.core.message.ConsumerMessage.ScreenApplied
import dev.tonholo.ssrcompose.core.message.ConsumerMessage.ViewportChanged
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
private const val ROOM_SETTLE_MS = 100L
private const val PLACE_GAP_MS = 10L
private val SHORTER_ROOM = Viewport(width = 400f, height = 500f)
private val SHORTEST_ROOM = Viewport(width = 400f, height = 300f)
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

    @Test
    fun `given a waiting viewport, when the reports are cleared, then it still goes out`() = runTest {
        // Arrange
        val queue = ReportQueue(clock = testScheduler.timeSource)
        val space = followRoom(queue = queue)
        settle(space = space, room = SHORTER_ROOM)
        queue.add(revision = PENDING, components = listOf(FIRST))

        // Act
        queue.clear()
        val sent = collectReports(queue = queue)
        runCurrent()

        // Assert
        assertEquals(expected = listOf(ViewportChanged(viewport = SHORTER_ROOM)), actual = sent)
    }

    @Test
    fun `given reports of an old revision, when a viewport waits, then only the viewport goes out`() = runTest {
        // Arrange
        val queue = ReportQueue(clock = testScheduler.timeSource)
        val space = followRoom(queue = queue)
        settle(space = space, room = SHORTER_ROOM)
        queue.add(revision = SHOWN, components = listOf(FIRST))

        // Act
        val sent = collectReports(queue = queue, isCurrent = { false })
        runCurrent()

        // Assert
        assertEquals(expected = listOf(ViewportChanged(viewport = SHORTER_ROOM)), actual = sent)
    }

    @Test
    fun `given a full window, when a viewport and a report wait, then the viewport takes the next place`() = runTest {
        // Arrange
        val queue = ReportQueue(clock = testScheduler.timeSource)
        val space = followRoom(queue = queue)
        val sent = collectReports(queue = queue)
        repeat(times = WINDOW_CAPACITY) {
            queue.add(revision = PENDING, components = listOf(FIRST))
            advance(milliseconds = PLACE_GAP_MS)
        }

        // Act
        queue.add(revision = PENDING, components = listOf(SECOND))
        settle(space = space, room = SHORTER_ROOM)
        advance(milliseconds = WINDOW_MS - testScheduler.currentTime - 1)
        val beforeOpening = sent.size
        advance(milliseconds = 1)
        val atTheFirstPlace = sent.drop(n = beforeOpening)
        advance(milliseconds = PLACE_GAP_MS)

        // Assert
        assertEquals(expected = WINDOW_CAPACITY, actual = beforeOpening)
        assertEquals(expected = listOf(ViewportChanged(viewport = SHORTER_ROOM)), actual = atTheFirstPlace)
        val report = ComponentMeasured(revision = PENDING, components = listOf(SECOND))
        assertEquals(expected = listOf(report), actual = sent.drop(n = WINDOW_CAPACITY + 1))
    }

    @Test
    fun `given a waiting viewport, when it returns to the last one told, then nothing goes out`() = runTest {
        // Arrange
        val queue = ReportQueue(clock = testScheduler.timeSource)
        val space = followRoom(queue = queue)
        val sent = collectReports(queue = queue)
        fillWindow(queue = queue)
        settle(space = space, room = SHORTER_ROOM)

        // Act
        settle(space = space, room = SPACE)
        advance(milliseconds = WINDOW_MS)
        settle(space = space, room = SHORTEST_ROOM)

        // Assert
        val viewports = sent.filterIsInstance<ViewportChanged>()
        assertEquals(expected = listOf(ViewportChanged(viewport = SHORTEST_ROOM)), actual = viewports)
    }

    @Test
    fun `given a settled room behind a full window, when the room changes again, then the old one is never sent`() =
        runTest {
            // Arrange
            val queue = ReportQueue(clock = testScheduler.timeSource)
            val space = followRoom(queue = queue)
            val sent = collectReports(queue = queue)
            fillWindow(queue = queue)
            settle(space = space, room = SHORTEST_ROOM)
            advance(milliseconds = WINDOW_MS - testScheduler.currentTime - 1)

            // Act
            changeRoom(space = space, room = SHORTER_ROOM)
            advance(milliseconds = WINDOW_MS)

            // Assert
            val viewports = sent.filterIsInstance<ViewportChanged>()
            assertEquals(expected = listOf(ViewportChanged(viewport = SHORTER_ROOM)), actual = viewports)
        }

    @Test
    fun `given a settled room behind a full window, when the space closes, then it is never sent`() = runTest {
        // Arrange
        val queue = ReportQueue(clock = testScheduler.timeSource)
        val space = followRoom(queue = queue)
        val sent = collectReports(queue = queue)
        fillWindow(queue = queue)
        settle(space = space, room = SHORTEST_ROOM)

        // Act
        changeRoom(space = space, room = null)
        advance(milliseconds = WINDOW_MS)

        // Assert
        assertEquals(expected = emptyList(), actual = sent.filterIsInstance<ViewportChanged>())
    }

    @Test
    fun `given an acknowledgement behind its reports, when a viewport is due, then they leave first`() = runTest {
        // Arrange
        val queue = ReportQueue(clock = testScheduler.timeSource)
        val space = followRoom(queue = queue)
        queue.add(revision = PENDING, components = listOf(FIRST))
        queue.acknowledge(revision = PENDING, shown = false)
        settle(space = space, room = SHORTER_ROOM)

        // Act
        val sent = collectReports(queue = queue)
        runCurrent()

        // Assert
        val expected = listOf(
            ComponentMeasured(revision = PENDING, components = listOf(FIRST)),
            ScreenApplied(revision = PENDING, shown = false),
            ViewportChanged(viewport = SHORTER_ROOM),
        )
        assertEquals(expected = expected, actual = sent)
    }

    @Test
    fun `given a confirmed group and later reports, when a viewport is due, then it follows the acknowledgement`() =
        runTest {
            // Arrange
            val queue = ReportQueue(clock = testScheduler.timeSource)
            val space = followRoom(queue = queue)
            queue.add(revision = PENDING, components = listOf(FIRST))
            queue.confirmWaiting(revision = PENDING)
            queue.add(revision = PENDING, components = listOf(SECOND))
            settle(space = space, room = SHORTER_ROOM)
            val sent = collectReports(queue = queue)
            runCurrent()

            // Act
            queue.acknowledge(revision = PENDING, shown = true)
            runCurrent()

            // Assert
            val expected = listOf(
                ComponentMeasured(revision = PENDING, components = listOf(FIRST)),
                ScreenApplied(revision = PENDING, shown = true),
                ViewportChanged(viewport = SHORTER_ROOM),
                ComponentMeasured(revision = PENDING, components = listOf(SECOND)),
            )
            assertEquals(expected = expected, actual = sent)
        }

    @Test
    fun `given sizes sent before their document was confirmed, when a viewport is due, then it waits for the answer`() =
        runTest {
            // Arrange
            val queue = ReportQueue(clock = testScheduler.timeSource)
            val space = followRoom(queue = queue)
            val sent = collectReports(queue = queue)
            queue.add(revision = PENDING, components = listOf(FIRST))
            runCurrent()
            queue.confirmWaiting(revision = PENDING)

            // Act
            settle(space = space, room = SHORTER_ROOM)
            queue.acknowledge(revision = PENDING, shown = true)
            runCurrent()

            // Assert
            val expected = listOf(
                ComponentMeasured(revision = PENDING, components = listOf(FIRST)),
                ScreenApplied(revision = PENDING, shown = true),
                ViewportChanged(viewport = SHORTER_ROOM),
            )
            assertEquals(expected = expected, actual = sent)
        }

    @Test
    fun `given an acknowledgement still leaving, when a size comes, then its report starts only after it left`() =
        runTest {
            // Arrange
            val queue = ReportQueue(clock = testScheduler.timeSource)
            val sent = collectReports(queue = queue, sendMillis = SLOW_SEND_MS)
            queue.acknowledge(revision = PENDING, shown = true)
            runCurrent()

            // Act
            queue.add(revision = PENDING, components = listOf(FIRST))
            runCurrent()
            val startedWhileLeaving = sent.toList()
            advance(milliseconds = SLOW_SEND_MS)

            // Assert
            val acknowledgement = ScreenApplied(revision = PENDING, shown = true)
            val report = ComponentMeasured(revision = PENDING, components = listOf(FIRST))
            assertEquals(expected = listOf(acknowledgement), actual = startedWhileLeaving)
            assertEquals(expected = listOf(acknowledgement, report), actual = sent)
        }

    @Test
    fun `given an acknowledgement still leaving, when the size behind it is dropped, then nothing follows`() =
        runTest {
            // Arrange
            val queue = ReportQueue(clock = testScheduler.timeSource)
            val sent = collectReports(queue = queue, sendMillis = SLOW_SEND_MS)
            queue.acknowledge(revision = PENDING, shown = true)
            runCurrent()
            queue.add(revision = PENDING, components = listOf(FIRST))
            runCurrent()

            // Act
            queue.clear()
            advance(milliseconds = SLOW_SEND_MS)

            // Assert
            assertEquals(expected = listOf(ScreenApplied(revision = PENDING, shown = true)), actual = sent)
        }

    @Test
    fun `given a busy waiting context, when a frame is acknowledged, then the message is handed over at once`() =
        runTest {
            // Arrange
            val queue = ReportQueue(clock = testScheduler.timeSource)
            val waitingContext = HeldDispatcher()
            val sent = mutableListOf<ConsumerMessage>()
            backgroundScope.launch {
                queue.sendPaced(
                    isPending = { false },
                    isCurrent = { true },
                    waitingContext = waitingContext,
                    send = { message -> sent.add(message) },
                )
            }
            runCurrent()
            waitingContext.hold()

            // Act
            queue.acknowledge(revision = PENDING, shown = true)
            runCurrent()

            // Assert
            assertEquals(expected = listOf(ScreenApplied(revision = PENDING, shown = true)), actual = sent.toList())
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

private suspend fun TestScope.followRoom(queue: ReportQueue): FakeScreenSpace {
    val space = FakeScreenSpace(initial = SPACE)
    queue.viewport.opening(viewport = SPACE) {}
    backgroundScope.launch { queue.viewport.follow(space = space) }
    runCurrent()
    return space
}

private fun TestScope.settle(space: FakeScreenSpace, room: Viewport) {
    changeRoom(space = space, room = room)
    advance(milliseconds = ROOM_SETTLE_MS)
}

private fun TestScope.changeRoom(space: FakeScreenSpace, room: Viewport?) {
    space.room = room
    Snapshot.sendApplyNotifications()
    runCurrent()
}

private fun TestScope.fillWindow(queue: ReportQueue) = repeat(times = WINDOW_CAPACITY) {
    queue.add(revision = PENDING, components = listOf(FIRST))
    runCurrent()
}

private fun List<ConsumerMessage>.reportedHeights(): List<Float> =
    filterIsInstance<ComponentMeasured>().flatMap { report -> report.components.map { it.height } }
