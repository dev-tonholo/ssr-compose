@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ConsumerMessage.ComponentMeasured
import dev.tonholo.ssrcompose.core.message.ConsumerMessage.ScreenApplied
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val SHOWN_REVISION = 3L
private const val PENDING_REVISION = 4L
private const val NEXT_REVISION = 5L
private const val SECOND_COMPONENT_ID = 4
private const val GROWTH = 4f
private const val SHOWN_INTERVAL_MS = 50L
private const val REPEATS = 3
private val ASKING_NODE = componentNode(id = COMPONENT_ID, name = COMPONENT).copy(measured = false)
private val CONFIRMING = Measurement(id = COMPONENT_ID, width = ASKING_NODE.width, height = ASKING_NODE.height)
private val NEWER = CONFIRMING.copy(height = CONFIRMING.height + GROWTH)
private val SECOND = Measurement(id = SECOND_COMPONENT_ID, width = 80f, height = 20f)
private val ASKING_DOCUMENT = documentOf(ASKING_NODE)

class ConsumerSessionConfirmedOrderTest {
    @Test
    fun `given a newer size before the screen is done, when sent, then it follows the acknowledgement`() = runTest {
        // Arrange
        val release = CompletableDeferred<Unit>()
        val harness = confirmedBehindASlowSend(release = release)

        // Act
        harness.report(revision = PENDING_REVISION, NEWER)
        harness.handle(revision = PENDING_REVISION, shown = true)
        release(gate = release)

        // Assert
        assertEquals(expected = listOf(measured(CONFIRMING), SHOWN, measured(NEWER)), actual = harness.sent())
    }

    @Test
    fun `given a newer size after the screen is done, when sent, then it follows the acknowledgement`() = runTest {
        // Arrange
        val release = CompletableDeferred<Unit>()
        val harness = confirmedBehindASlowSend(release = release)
        harness.handle(revision = PENDING_REVISION, shown = true)

        // Act
        harness.report(revision = PENDING_REVISION, NEWER)
        release(gate = release)

        // Assert
        assertEquals(expected = listOf(measured(CONFIRMING), SHOWN, measured(NEWER)), actual = harness.sent())
    }

    @Test
    fun `given the confirming size already sent, when a newer one arrives, then it waits for the acknowledgement`() =
        runTest {
            // Arrange
            val release = CompletableDeferred<Unit>()
            val harness = confirmedBehindASlowSend(release = release)
            release(gate = release)
            harness.report(revision = PENDING_REVISION, NEWER)
            advance(milliseconds = SHOWN_INTERVAL_MS)
            val beforeDone = harness.sent()

            // Act
            harness.handle(revision = PENDING_REVISION, shown = true)
            advance(milliseconds = SHOWN_INTERVAL_MS)

            // Assert
            assertEquals(expected = listOf<ConsumerMessage>(measured(CONFIRMING)), actual = beforeDone)
            assertEquals(expected = listOf(measured(CONFIRMING), SHOWN, measured(NEWER)), actual = harness.sent())
        }

    @Test
    fun `given the confirming size still being sent, when a newer one arrives, then it follows the acknowledgement`() =
        runTest {
            // Arrange
            val release = CompletableDeferred<Unit>()
            val harness = holdingAskingDocument()
            harness.connection.beforeSend = { release.await() }
            harness.report(revision = PENDING_REVISION, CONFIRMING)
            harness.session.confirmPending(revision = PENDING_REVISION)

            // Act
            harness.report(revision = PENDING_REVISION, NEWER)
            harness.handle(revision = PENDING_REVISION, shown = true)
            release(gate = release)

            // Assert
            assertEquals(expected = listOf(measured(CONFIRMING), SHOWN, measured(NEWER)), actual = harness.sent())
        }

    @Test
    fun `given a size sent before confirming, when a newer one arrives, then it waits for the acknowledgement`() =
        runTest {
            // Arrange
            val harness = holdingAskingDocument()
            harness.report(revision = PENDING_REVISION, CONFIRMING)
            harness.session.confirmPending(revision = PENDING_REVISION)
            harness.report(revision = PENDING_REVISION, NEWER)
            advance(milliseconds = SHOWN_INTERVAL_MS)
            val beforeDone = harness.sent()

            // Act
            harness.handle(revision = PENDING_REVISION, shown = true)
            advance(milliseconds = SHOWN_INTERVAL_MS)

            // Assert
            assertEquals(expected = listOf<ConsumerMessage>(measured(CONFIRMING)), actual = beforeDone)
            assertEquals(expected = listOf(measured(CONFIRMING), SHOWN, measured(NEWER)), actual = harness.sent())
        }

    @Test
    fun `given a document confirmed with no size reported, when one arrives, then it waits for the acknowledgement`() =
        runTest {
            // Arrange
            val harness = holdingAskingDocument()
            harness.session.confirmPending(revision = PENDING_REVISION)
            harness.report(revision = PENDING_REVISION, NEWER)
            advance(milliseconds = SHOWN_INTERVAL_MS)
            val beforeDone = harness.sent()

            // Act
            harness.handle(revision = PENDING_REVISION, shown = true)
            advance(milliseconds = SHOWN_INTERVAL_MS)

            // Assert
            assertEquals(expected = emptyList(), actual = beforeDone)
            assertEquals(expected = listOf(SHOWN, measured(NEWER)), actual = harness.sent())
        }

    @Test
    fun `given a first size of another component after confirming, when sent, then it follows the acknowledgement`() =
        runTest {
            // Arrange
            val release = CompletableDeferred<Unit>()
            val harness = confirmedBehindASlowSend(release = release)

            // Act
            harness.report(revision = PENDING_REVISION, SECOND)
            harness.handle(revision = PENDING_REVISION, shown = true)
            release(gate = release)

            // Assert
            assertEquals(expected = listOf(measured(CONFIRMING), SHOWN, measured(SECOND)), actual = harness.sent())
        }

    @Test
    fun `given both groups waiting, when a new screen arrives, then neither of them is sent`() = runTest {
        // Arrange
        val release = CompletableDeferred<Unit>()
        val harness = confirmedBehindASlowSend(release = release)
        harness.report(revision = PENDING_REVISION, NEWER)
        harness.handle(revision = PENDING_REVISION, shown = true)

        // Act
        harness.offerScreen(revision = NEXT_REVISION)
        runCurrent()
        release(gate = release)

        // Assert
        assertEquals(expected = emptyList(), actual = harness.sent())
    }

    @Test
    fun `given both groups waiting, when a mismatch replaces the screen, then only the first and its answer go`() =
        runTest {
            // Arrange
            val release = CompletableDeferred<Unit>()
            val harness = confirmedBehindASlowSend(release = release)
            harness.report(revision = PENDING_REVISION, NEWER)
            harness.handle(revision = PENDING_REVISION, shown = true)

            // Act
            harness.session.reportMismatch(revision = PENDING_REVISION, component = COMPONENT)
            release(gate = release)

            // Assert
            assertEquals(expected = listOf(measured(CONFIRMING), SHOWN), actual = harness.sent())
        }

    @Test
    fun `given a newer size reported three times, when sent, then it goes out once`() = runTest {
        // Arrange
        val release = CompletableDeferred<Unit>()
        val harness = confirmedBehindASlowSend(release = release)

        // Act
        repeat(times = REPEATS) { harness.report(revision = PENDING_REVISION, NEWER) }
        harness.handle(revision = PENDING_REVISION, shown = true)
        release(gate = release)
        advance(milliseconds = SHOWN_INTERVAL_MS)

        // Assert
        assertEquals(expected = listOf(measured(CONFIRMING), SHOWN, measured(NEWER)), actual = harness.sent())
    }

    @Test
    fun `given a component in both groups, when both are sent, then its newer size is the one remembered as sent`() =
        runTest {
            // Arrange
            val release = CompletableDeferred<Unit>()
            val harness = confirmedBehindASlowSend(release = release)
            val node = harness.showing().applied.componentsById.getValue(key = COMPONENT_ID)
            harness.report(revision = PENDING_REVISION, NEWER)
            harness.handle(revision = PENDING_REVISION, shown = true)
            release(gate = release)
            val stateLed = harness.session.stateLed

            // Act
            stateLed.components.observe(node = node, generation = stateLed.generation()) { NEWER }

            // Assert
            assertFalse(actual = COMPONENT_ID in stateLed.ids)
        }

    @Test
    fun `given a confirming size that has not left, when its component grows, then the component leads its own size`() =
        runTest {
            // Arrange
            val release = CompletableDeferred<Unit>()
            val harness = confirmedBehindASlowSend(release = release)
            val node = harness.showing().applied.componentsById.getValue(key = COMPONENT_ID)
            val stateLed = harness.session.stateLed

            // Act
            stateLed.components.observe(node = node, generation = stateLed.generation()) { NEWER }
            harness.report(revision = PENDING_REVISION, NEWER)
            harness.handle(revision = PENDING_REVISION, shown = true)
            release(gate = release)

            // Assert
            assertTrue(actual = COMPONENT_ID in stateLed.ids)
            assertEquals(expected = listOf(measured(CONFIRMING), SHOWN, measured(NEWER)), actual = harness.sent())
        }
}

private val SHOWN = ScreenApplied(revision = PENDING_REVISION, shown = true)

private fun measured(measurement: Measurement) =
    ComponentMeasured(revision = PENDING_REVISION, components = listOf(measurement))

/** Confirms a pending document while the answer for the one before is still being sent, so its report waits. */
private fun TestScope.confirmedBehindASlowSend(release: CompletableDeferred<Unit>): Harness {
    val harness = showingDocument(revision = SHOWN_REVISION)
    harness.connection.beforeSend = { release.await() }
    harness.handle(revision = SHOWN_REVISION, shown = true)
    harness.deliverScreen(document = ASKING_DOCUMENT, revision = PENDING_REVISION, pending = true)
    harness.report(revision = PENDING_REVISION, CONFIRMING)
    harness.session.confirmPending(revision = PENDING_REVISION)
    return harness
}

private fun TestScope.holdingAskingDocument(): Harness {
    val harness = showingDocument(revision = SHOWN_REVISION)
    harness.handle(revision = SHOWN_REVISION, shown = true)
    harness.deliverScreen(document = ASKING_DOCUMENT, revision = PENDING_REVISION, pending = true)
    return harness
}

private fun TestScope.release(gate: CompletableDeferred<Unit>) {
    gate.complete(value = Unit)
    runCurrent()
    advance(milliseconds = SHOWN_INTERVAL_MS)
}

/** Leaves out the screen request and the answer for the document shown first. */
private fun Harness.sent() = connection.messagesAfterIntroduction().drop(n = 2)
