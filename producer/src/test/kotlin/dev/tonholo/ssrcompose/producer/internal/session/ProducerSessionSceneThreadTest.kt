package dev.tonholo.ssrcompose.producer.internal.session

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import dev.tonholo.ssrcompose.producer.Producer
import dev.tonholo.ssrcompose.producer.ProducerEvent
import dev.tonholo.ssrcompose.producer.ProducerLimits
import dev.tonholo.ssrcompose.producer.internal.ProducerEnvironment
import dev.tonholo.ssrcompose.producer.testing.testServerTextLayout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout

private val SCENE_TASK_LIMIT = 200.milliseconds
private val LONGEST_BLOCK = 10.seconds

class ProducerSessionSceneThreadTest {
    @Test
    fun `given a screen whose composition blocks, when the limit passes, then it is reported while it blocks`() =
        runTest {
            // Arrange
            val block = SceneThreadBlock()
            val producer = watchedProducer { block.hold() }
            val reported = async(context = Dispatchers.Default, start = CoroutineStart.UNDISPATCHED) {
                producer.firstSceneThreadHeld()
            }
            withClient(producer = producer) { client ->
                try {
                    // Act
                    client.request(screen = HOME)
                    val event = reported.awaitReport()
                    block.entered.awaitCompleted()
                    val stillBlocking = !block.left.isCompleted
                    block.release()
                    client.awaitScreen()

                    // Assert
                    assertEquals(expected = HOME, actual = event.screen)
                    assertTrue(actual = stillBlocking)
                } finally {
                    block.release()
                }
            }
        }

    @Test
    fun `given a screen with an effect that blocks, when the limit passes, then it is reported while it blocks`() =
        runTest {
            // Arrange
            val block = SceneThreadBlock()
            val start = CompletableDeferred<Unit>()
            val producer = watchedProducer {
                LaunchedEffect(Unit) {
                    start.await()
                    block.hold()
                }
            }
            withClient(producer = producer) { client ->
                try {
                    client.open(screen = HOME)
                    val reported = async(context = Dispatchers.Default, start = CoroutineStart.UNDISPATCHED) {
                        producer.firstSceneThreadHeld()
                    }

                    // Act
                    start.complete(value = Unit)
                    val event = reported.awaitReport()
                    block.entered.awaitCompleted()
                    val stillBlocking = !block.left.isCompleted

                    // Assert
                    assertEquals(expected = HOME, actual = event.screen)
                    assertTrue(actual = stillBlocking)
                } finally {
                    block.release()
                }
            }
        }

    @Test
    fun `given an app that leaves while an effect blocks, when the limit passes, then it is still reported`() =
        runTest {
            // Arrange
            val block = SceneThreadBlock()
            val start = CompletableDeferred<Unit>()
            val producer = watchedProducer {
                LaunchedEffect(Unit) {
                    start.await()
                    block.hold()
                }
            }
            withClient(producer = producer) { client ->
                try {
                    client.open(screen = HOME)
                    val reported = async(context = Dispatchers.Default, start = CoroutineStart.UNDISPATCHED) {
                        producer.firstSceneThreadHeld()
                    }
                    start.complete(value = Unit)
                    block.entered.awaitCompleted()

                    // Act
                    client.leave()
                    val event = reported.awaitReport()
                    val stillBlocking = !block.left.isCompleted

                    // Assert
                    assertEquals(expected = HOME, actual = event.screen)
                    assertTrue(actual = stillBlocking)
                } finally {
                    block.release()
                }
            }
        }
}

private class SceneThreadBlock {
    private val released = CompletableDeferred<Unit>()
    val entered = CompletableDeferred<Unit>()
    val left = CompletableDeferred<Unit>()

    fun hold() {
        entered.complete(value = Unit)
        runBlocking { withTimeout(timeout = LONGEST_BLOCK) { released.await() } }
        left.complete(value = Unit)
    }

    fun release() {
        released.complete(value = Unit)
    }
}

private fun TestScope.watchedProducer(screen: @Composable () -> Unit): Producer = screenProducer(
    HOME to screen,
    limits = ProducerLimits(sceneTaskLimit = SCENE_TASK_LIMIT),
    environment = ProducerEnvironment(textLayout = testServerTextLayout()),
)

private suspend fun Producer.firstSceneThreadHeld(): ProducerEvent.SceneThreadHeld =
    events.filterIsInstance<ProducerEvent.SceneThreadHeld>().first()

private suspend fun <T> Deferred<T>.awaitReport(): T = awaitInRealTime { await() }
