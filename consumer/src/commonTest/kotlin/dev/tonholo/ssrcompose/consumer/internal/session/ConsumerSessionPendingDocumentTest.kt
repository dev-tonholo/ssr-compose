@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.session

import app.cash.turbine.test
import dev.tonholo.ssrcompose.consumer.ScreenProblem
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val SHOWN_REVISION = 3L
private const val PENDING_REVISION = 4L
private const val OTHER_SCREEN = "profile"
private const val NEW_COMPONENT_ID = 3
private const val NEXT_PENDING_REVISION = 5L
private const val FINAL_REVISION = 6L

class ConsumerSessionPendingDocumentTest {
    @Test
    fun `given a shown document, when a pending update arrives, then it is held aside and the shown one stays`() =
        runTest {
            // Arrange
            val harness = showingDocument(revision = SHOWN_REVISION)

            // Act
            harness.deliverScreen(document = OTHER_DOCUMENT, revision = PENDING_REVISION, pending = true)

            // Assert
            val pending = assertNotNull(actual = harness.session.pendingDocument.value)
            assertEquals(expected = PENDING_REVISION, actual = pending.revision)
            assertEquals(expected = OTHER_DOCUMENT, actual = pending.document)
            val shown = harness.showing()
            assertEquals(expected = SHOWN_REVISION, actual = shown.revision)
            assertEquals(expected = DOCUMENT, actual = shown.document)
        }

    @Test
    fun `given two pending steps, when their document is shown, then both changes are published`() = runTest {
        // Arrange
        val removed = componentNode(id = COMPONENT_ID, name = COMPONENT)
        val added = componentNode(id = NEW_COMPONENT_ID, name = OTHER_COMPONENT)
        val harness = showingDocument(revision = SHOWN_REVISION)
        harness.deliverScreen(document = documentOf(removed, added), revision = PENDING_REVISION, pending = true)
        val first = assertNotNull(actual = harness.session.pendingDocument.value)
        val latest = documentOf(added)
        harness.deliverScreen(document = latest, revision = NEXT_PENDING_REVISION, pending = true)
        val second = assertNotNull(actual = harness.session.pendingDocument.value)

        // Act
        harness.deliverScreen(document = latest, revision = FINAL_REVISION)

        // Assert
        val shown = harness.showing()
        assertEquals(expected = setOf(NEW_COMPONENT_ID), actual = shown.changes.changedComponentIds)
        assertEquals(expected = setOf(COMPONENT_ID), actual = shown.changes.leftComponentIds)
        assertSame(
            expected = first.applied.componentsById.getValue(key = NEW_COMPONENT_ID),
            actual = second.applied.componentsById.getValue(key = NEW_COMPONENT_ID),
        )
        assertSame(expected = second.document, actual = shown.document)
    }

    @Test
    fun `given an open screen, when a pending Screen of another name arrives, then nothing is pending`() = runTest {
        // Arrange
        val harness = acceptedHarness()

        // Act
        harness.deliverScreen(screen = OTHER_SCREEN, revision = PENDING_REVISION, pending = true)

        // Assert
        assertNull(actual = harness.session.pendingDocument.value)
    }

    @Test
    fun `given a pending document, when a Screen that is not pending arrives, then nothing is pending`() = runTest {
        // Arrange
        val harness = holdingPending(revision = PENDING_REVISION)

        // Act
        harness.deliverScreen(document = OTHER_DOCUMENT)

        // Assert
        assertNull(actual = harness.session.pendingDocument.value)
    }

    @Test
    fun `given a pending document, when the screen is unavailable, then nothing is pending`() = runTest {
        // Arrange
        val harness = holdingPending(revision = PENDING_REVISION)

        // Act
        harness.deliverUnavailable()

        // Assert
        assertNull(actual = harness.session.pendingDocument.value)
    }

    @Test
    fun `given a pending document, when the connection ends, then nothing is pending`() = runTest {
        // Arrange
        val harness = holdingPending(revision = PENDING_REVISION)
        harness.handleLastFrame()

        // Act
        harness.connection.end()
        runCurrent()

        // Assert
        assertNull(actual = harness.session.pendingDocument.value)
    }

    @Test
    fun `given a pending document after a problem, when the user retries, then nothing is pending`() = runTest {
        // Arrange
        val harness = acceptedHarness()
        harness.deliverUnavailable()
        harness.deliverScreen(revision = PENDING_REVISION, pending = true)

        // Act
        harness.session.retry()
        runCurrent()

        // Assert
        assertNull(actual = harness.session.pendingDocument.value)
    }

    @Test
    fun `given a problem and a pending document without an answer, when asked, then the problem offers no retry`() =
        runTest {
            // Arrange
            val harness = acceptedHarness()
            harness.deliverUnavailable()

            // Act
            harness.deliverScreen(revision = PENDING_REVISION, pending = true)

            // Assert
            assertEquals(expected = false, actual = harness.session.offersRetry)
        }

    @Test
    fun `given a problem and a pending document the screen declined, when asked, then the problem offers a retry`() =
        runTest {
            // Arrange
            val harness = acceptedHarness()
            harness.deliverUnavailable()
            harness.deliverScreen(revision = PENDING_REVISION, pending = true)

            // Act
            harness.handle(revision = PENDING_REVISION, shown = false)

            // Assert
            assertEquals(expected = true, actual = harness.session.offersRetry)
        }

    @Test
    fun `given a pending document without an answer, when a later problem arrives, then it offers a retry`() =
        runTest {
            // Arrange
            val harness = acceptedHarness()
            harness.deliverUnavailable()
            harness.deliverScreen(revision = PENDING_REVISION, pending = true)

            // Act
            harness.connection.deliver(
                message = ProducerMessage.ScreenUnavailable(screen = SCREEN, reason = UNAVAILABLE_REASON),
            )
            runCurrent()

            // Assert
            assertEquals(expected = true, actual = harness.session.offersRetry)
        }

    @Test
    fun `given a pending document, when a mismatch is reported for it, then the screen is a mismatch`() = runTest {
        // Arrange
        val harness = showingDocument(revision = SHOWN_REVISION)
        harness.deliverScreen(revision = PENDING_REVISION, pending = true)

        // Act
        harness.session.reportMismatch(revision = PENDING_REVISION, component = COMPONENT)

        // Assert
        assertEquals(expected = ScreenProblem.Mismatch(component = COMPONENT), actual = harness.problem())
        assertNull(actual = harness.session.pendingDocument.value)
    }

    @Test
    fun `given a pending update, when a mismatch is reported for the shown document, then nothing is pending`() =
        runTest {
            // Arrange
            val harness = showingDocument(revision = SHOWN_REVISION)
            harness.deliverScreen(revision = PENDING_REVISION, pending = true)

            // Act
            harness.session.reportMismatch(revision = SHOWN_REVISION, component = COMPONENT)

            // Assert
            assertNull(actual = harness.session.pendingDocument.value)
        }

    @Test
    fun `given a pending document, when a new state is published, then nothing is pending any more`() = runTest {
        // Arrange
        val harness = holdingPending(revision = PENDING_REVISION)
        val pendingAtEachState = harness.session.state.map { harness.session.pendingDocument.value }

        pendingAtEachState.test {
            skipItems(count = 1)

            // Act
            harness.session.reportMismatch(revision = PENDING_REVISION, component = COMPONENT)

            // Assert
            assertNull(actual = awaitItem())
        }
    }

    @Test
    fun `given a pending first document, when reported unreadable, then the conversation ends as AnswerUnreadable`() =
        runTest {
            // Arrange
            val harness = holdingPending(revision = PENDING_REVISION)

            // Act
            harness.session.reportUnreadable(revision = PENDING_REVISION)
            runCurrent()

            // Assert
            assertEquals(expected = ScreenProblem.AnswerUnreadable, actual = harness.problem())
            assertNull(actual = harness.session.pendingDocument.value)
        }

    @Test
    fun `given a pending update, when it is reported unreadable, then the conversation ends as AnswerUnreadable`() =
        runTest {
            // Arrange
            val harness = showingDocument(revision = SHOWN_REVISION)
            harness.deliverScreen(revision = PENDING_REVISION, pending = true)

            // Act
            harness.session.reportUnreadable(revision = PENDING_REVISION)
            runCurrent()

            // Assert
            assertEquals(expected = ScreenProblem.AnswerUnreadable, actual = harness.problem())
            assertNull(actual = harness.session.pendingDocument.value)
        }
}
