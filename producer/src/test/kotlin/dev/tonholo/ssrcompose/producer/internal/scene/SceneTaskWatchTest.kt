package dev.tonholo.ssrcompose.producer.internal.scene

import dev.tonholo.ssrcompose.producer.ProducerEvent
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

private const val SCREEN = "home"
private const val SHORT_TASKS = 10
private val LIMIT = 1.seconds
private val UNDER_LIMIT = LIMIT / 2
private val PAST_LIMIT = LIMIT * 2

@OptIn(ExperimentalCoroutinesApi::class)
class SceneTaskWatchTest {
    private val events = mutableListOf<ProducerEvent.SceneThreadHeld>()

    private fun TestScope.watch(): CoroutineContext {
        val watch = SceneTaskWatch(
            limit = LIMIT,
            clock = testScheduler.timeSource,
            report = { event -> events.add(event) },
        )
        backgroundScope.launch { watch.reportLongTasks() }
        return watch.marksTasksOf(screen = SCREEN)
    }

    @Test
    fun `given a task that passes the limit, when it still runs, then one event names the screen and the time`() =
        runTest {
            // Arrange
            val watch = watch()
            var whileRunning = emptyList<ProducerEvent.SceneThreadHeld>()

            // Act
            withContext(context = watch) {
                advanceTimeBy(delayTime = PAST_LIMIT)
                whileRunning = events.toList()
            }

            // Assert
            assertEquals(
                expected = listOf(ProducerEvent.SceneThreadHeld(screen = SCREEN, heldFor = LIMIT)),
                actual = whileRunning,
            )
        }

    @Test
    fun `given a task already past the limit, when the watch starts, then the event has the whole time it held`() =
        runTest {
            // Arrange
            val watch = SceneTaskWatch(
                limit = LIMIT,
                clock = testScheduler.timeSource,
                report = { event -> events.add(event) },
            )

            // Act
            withContext(context = watch.marksTasksOf(screen = SCREEN)) {
                advanceTimeBy(delayTime = PAST_LIMIT)
                backgroundScope.launch { watch.reportLongTasks() }
                runCurrent()
            }

            // Assert
            assertEquals(
                expected = listOf(ProducerEvent.SceneThreadHeld(screen = SCREEN, heldFor = PAST_LIMIT)),
                actual = events,
            )
        }

    @Test
    fun `given a watch that never gets its turn, when a task ends past the limit, then the event has the time it held`() =
        runTest {
            // Arrange
            val watch = SceneTaskWatch(
                limit = LIMIT,
                clock = testScheduler.timeSource,
                report = { event -> events.add(event) },
            )

            // Act
            withContext(context = watch.marksTasksOf(screen = SCREEN)) { advanceTimeBy(delayTime = PAST_LIMIT) }

            // Assert
            assertEquals(
                expected = listOf(ProducerEvent.SceneThreadHeld(screen = SCREEN, heldFor = PAST_LIMIT)),
                actual = events,
            )
        }

    @Test
    fun `given a task past three times the limit, when it runs, then there is still one event`() = runTest {
        // Arrange
        val watch = watch()

        // Act
        withContext(context = watch) { advanceTimeBy(delayTime = LIMIT * 3 + UNDER_LIMIT) }

        // Assert
        assertEquals(expected = 1, actual = events.size)
    }

    @Test
    fun `given a task under the limit, when it ends, then nothing is reported, also later`() = runTest {
        // Arrange
        val watch = watch()

        // Act
        withContext(context = watch) { advanceTimeBy(delayTime = UNDER_LIMIT) }
        advanceTimeBy(delayTime = PAST_LIMIT)

        // Assert
        assertEquals(expected = emptyList(), actual = events)
    }

    @Test
    fun `given many short tasks that together pass the limit, when they run, then nothing is reported`() = runTest {
        // Arrange
        val watch = watch()

        // Act
        repeat(times = SHORT_TASKS) {
            withContext(context = watch) { advanceTimeBy(delayTime = UNDER_LIMIT) }
        }

        // Assert
        assertEquals(expected = emptyList(), actual = events)
    }

    @Test
    fun `given a task inside another task, when both pass the limit, then one event is reported`() = runTest {
        // Arrange
        val watch = watch()

        // Act
        withContext(context = watch) {
            advanceTimeBy(delayTime = PAST_LIMIT)
            launch(context = watch, start = CoroutineStart.UNDISPATCHED) { advanceTimeBy(delayTime = PAST_LIMIT) }
        }

        // Assert
        assertEquals(expected = 1, actual = events.size)
    }

    @Test
    fun `given a second long task of the same screen, when it passes the limit, then it is reported too`() = runTest {
        // Arrange
        val watch = watch()
        withContext(context = watch) { advanceTimeBy(delayTime = PAST_LIMIT) }

        // Act
        withContext(context = watch) { advanceTimeBy(delayTime = PAST_LIMIT) }

        // Assert
        assertEquals(expected = 2, actual = events.size)
    }

    @Test
    fun `given work of a screen on another thread, when it passes the limit, then nothing is reported`() = runTest {
        // Arrange
        val watch = watch()
        val working = CompletableDeferred<Unit>()
        val done = CompletableDeferred<Unit>()
        val screen = launch(context = watch) {
            withContext(context = Dispatchers.IO) {
                working.complete(value = Unit)
                runBlocking { done.await() }
            }
        }
        working.await()

        // Act
        advanceTimeBy(delayTime = PAST_LIMIT)
        val whileWorking = events.toList()
        done.complete(value = Unit)
        screen.join()

        // Assert
        assertEquals(expected = emptyList(), actual = whileWorking)
    }

    @Test
    fun `given a short task right before a long one, when the long one passes the limit, then one event is reported`() =
        runTest {
            // Arrange
            val watch = watch()
            withContext(context = watch) { runCurrent() }

            // Act
            withContext(context = watch) { advanceTimeBy(delayTime = PAST_LIMIT) }

            // Assert
            assertEquals(expected = 1, actual = events.size)
        }
}
