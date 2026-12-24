@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.core.message.ActionId
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val MANY_TAPS = 40
private const val MOST_TAPS_KEPT = 33
private val FIRST_TAP = ActionId(value = "a1")
private val SECOND_TAP = ActionId(value = "a2")
private val THIRD_TAP = ActionId(value = "a3")

class ConsumerSessionTriggerTest {
    @Test
    fun `given a shown screen, when an action is triggered, then a Trigger with no arguments is sent`() = runTest {
        // Arrange
        val harness = showingDocument(revision = 1L)

        // Act
        harness.trigger(actions = listOf(FIRST_TAP))

        // Assert
        assertEquals(expected = listOf(triggerOf(action = FIRST_TAP)), actual = harness.triggersSent())
    }

    @Test
    fun `given a newer pending screen, when the shown one is tapped, then the Trigger is sent`() = runTest {
        // Arrange
        val harness = showingDocument(revision = 1L)
        harness.deliverScreen(revision = 2L, pending = true)

        // Act
        harness.trigger(actions = listOf(FIRST_TAP))

        // Assert
        assertEquals(expected = listOf(triggerOf(action = FIRST_TAP)), actual = harness.triggersSent())
    }

    @Test
    fun `given two taps, when the first is slow to leave, then they leave in order`() = runTest {
        // Arrange
        val harness = showingDocument(revision = 1L)
        val released = CompletableDeferred<Unit>()
        harness.connection.beforeSend = {
            harness.connection.beforeSend = {}
            released.await()
        }

        // Act
        harness.trigger(actions = listOf(FIRST_TAP, SECOND_TAP, THIRD_TAP))
        released.complete(value = Unit)
        runCurrent()

        // Assert
        val expected = listOf(FIRST_TAP, SECOND_TAP, THIRD_TAP).map(::triggerOf)
        assertEquals(expected = expected, actual = harness.triggersSent())
    }

    @Test
    fun `given a send that is stuck, when 40 taps arrive, then at most 33 are sent`() = runTest {
        // Arrange
        val harness = showingDocument(revision = 1L)
        val released = CompletableDeferred<Unit>()
        harness.connection.beforeSend = { released.await() }
        val taps = List(size = MANY_TAPS) { index -> ActionId(value = "a$index") }

        // Act
        harness.trigger(actions = taps)
        released.complete(value = Unit)
        runCurrent()

        // Assert
        val sent = harness.triggersSent()
        assertTrue(actual = sent.size in 2..MOST_TAPS_KEPT, message = "Sent ${sent.size} taps")
        assertEquals(expected = taps.take(n = sent.size).map(::triggerOf), actual = sent)
    }

    @Test
    fun `given a screen that shows a problem, when an action is triggered, then nothing is sent`() = runTest {
        // Arrange
        val harness = showingDocument(revision = 1L)
        harness.deliverUnavailable()

        // Act
        harness.trigger(actions = listOf(FIRST_TAP))

        // Assert
        assertEquals(expected = emptyList(), actual = harness.triggersSent())
    }

    @Test
    fun `given a waiting tap when the screen fails, when the user retries, then it is not sent`() = runTest {
        // Arrange
        val harness = showingDocument(revision = 1L)
        val released = CompletableDeferred<Unit>()
        harness.connection.beforeSend = { released.await() }
        harness.trigger(actions = listOf(FIRST_TAP, SECOND_TAP))
        harness.deliverUnavailable()

        // Act
        harness.session.retry()
        runCurrent()
        released.complete(value = Unit)
        runCurrent()

        // Assert
        assertEquals(expected = listOf(triggerOf(action = FIRST_TAP)), actual = harness.triggersSent())
    }

    @Test
    fun `given a waiting tap when the conversation ends, when introduced again, then it is not sent`() = runTest {
        // Arrange
        val second = FakeConnection()
        val harness = Harness(scope = this, connections = mutableListOf(FakeConnection(), second))
        harness.start()
        runCurrent()
        harness.accept()
        harness.deliverScreen(revision = 1L)
        harness.connection.beforeSend = { CompletableDeferred<Unit>().await() }
        harness.trigger(actions = listOf(FIRST_TAP, SECOND_TAP))
        harness.connection.end()
        runCurrent()

        // Act
        harness.session.retry()
        runCurrent()
        second.deliver(message = ACCEPTED)
        runCurrent()
        harness.deliverScreen(revision = 1L, on = second)

        // Assert
        assertEquals(expected = emptyList(), actual = harness.triggersSent(on = second))
    }
}

private fun Harness.trigger(actions: List<ActionId>) {
    actions.forEach { action -> session.trigger(action = action) }
    scope.runCurrent()
}

private fun Harness.triggersSent(on: FakeConnection = connection): List<ConsumerMessage.Trigger> =
    on.messagesAfterIntroduction().filterIsInstance<ConsumerMessage.Trigger>()

private fun triggerOf(action: ActionId) = ConsumerMessage.Trigger(action = action, arguments = emptyList())
