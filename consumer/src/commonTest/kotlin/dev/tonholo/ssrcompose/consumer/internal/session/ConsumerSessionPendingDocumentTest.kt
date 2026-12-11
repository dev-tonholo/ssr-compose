@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.session

import app.cash.turbine.test
import dev.tonholo.ssrcompose.consumer.ScreenProblem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val SHOWN_REVISION = 3L
private const val PENDING_REVISION = 4L
private const val OTHER_SCREEN = "profile"

class ConsumerSessionPendingDocumentTest {
    @Test
    fun `given a shown document, when a pending update arrives, then it is held aside and the shown one stays`() =
        runTest {
            // Arrange
            val harness = showingDocument(revision = SHOWN_REVISION)

            // Act
            harness.deliverScreen(document = OTHER_DOCUMENT, revision = PENDING_REVISION, pending = true)

            // Assert
            val expected = PendingDocument(revision = PENDING_REVISION, document = OTHER_DOCUMENT)
            assertEquals(expected = expected, actual = harness.session.pendingDocument.value)
            val shown = SessionState.Showing(revision = SHOWN_REVISION, document = DOCUMENT)
            assertEquals(expected = shown, actual = harness.session.state.value)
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
