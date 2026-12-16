@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.consumer.ScreenProblem
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val SHOWN_REVISION = 7L
private const val FIRST_REVISION = 3L
private const val STALE_REVISION = 2L
private const val MISMATCHED_REVISION = 5L
private const val NEXT_REVISION = FIRST_REVISION + 1
private const val SECOND_COMPONENT_ID = 3
private const val SECOND_COMPONENT_NAME = "Badge"

class ConsumerSessionShownDocumentTest {
    @Test
    fun `given an accepted session, when a Screen with revision 7 arrives, then the shown revision is 7`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        harness.start()
        runCurrent()
        harness.accept()

        // Act
        harness.deliverScreen(revision = SHOWN_REVISION)

        // Assert
        assertEquals(expected = SHOWN_REVISION, actual = harness.showing().revision)
    }

    @Test
    fun `given a shown document, when a pending Screen arrives, then the shown document stays`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        harness.start()
        runCurrent()
        harness.accept()
        harness.deliverScreen(document = DOCUMENT)
        val shown = harness.showing()

        // Act
        harness.deliverScreen(document = OTHER_DOCUMENT, pending = true)

        // Assert
        assertEquals(expected = shown, actual = harness.showing())
    }

    @Test
    fun `given no shown document, when a pending Screen arrives, then nothing is shown`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        harness.start()
        runCurrent()
        harness.accept()

        // Act
        harness.deliverScreen(pending = true)

        // Assert
        assertEquals(expected = SessionState.Connecting, actual = harness.session.state.value)
    }

    @Test
    fun `given a shown document of revision 5, when a mismatch is reported for revision 5, then it is a mismatch`() =
        runTest {
            // Arrange
            val harness = Harness(scope = this)
            harness.start()
            runCurrent()
            harness.accept()
            harness.deliverScreen(revision = MISMATCHED_REVISION)

            // Act
            harness.session.reportMismatch(revision = MISMATCHED_REVISION, component = COMPONENT)

            // Assert
            assertEquals(expected = ScreenProblem.Mismatch(component = COMPONENT), actual = harness.problem())
        }

    @Test
    fun `given a shown document of revision 3, when a mismatch is reported for revision 2, then the document stays`() =
        runTest {
            // Arrange
            val harness = Harness(scope = this)
            harness.start()
            runCurrent()
            harness.accept()
            harness.deliverScreen(revision = FIRST_REVISION)

            // Act
            harness.session.reportMismatch(revision = STALE_REVISION, component = COMPONENT)

            // Assert
            val shown = harness.showing()
            assertEquals(expected = FIRST_REVISION, actual = shown.revision)
            assertEquals(expected = DOCUMENT, actual = shown.document)
        }

    @Test
    fun `given a shown document, when it is reported unreadable, then the conversation ends as unreadable`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        harness.start()
        runCurrent()
        harness.accept()
        harness.deliverScreen(revision = FIRST_REVISION)

        // Act
        harness.session.reportUnreadable(revision = FIRST_REVISION)
        runCurrent()

        // Assert
        assertEquals(expected = ScreenProblem.AnswerUnreadable, actual = harness.problem())
        assertTrue(actual = harness.connection.closed)
    }

    @Test
    fun `given a document reported unreadable, when the user retries, then the app is introduced again`() = runTest {
        // Arrange
        val second = FakeConnection()
        val harness = Harness(scope = this, connections = mutableListOf(FakeConnection(), second))
        harness.start()
        runCurrent()
        harness.accept()
        harness.deliverScreen(revision = FIRST_REVISION)
        harness.session.reportUnreadable(revision = FIRST_REVISION)
        runCurrent()

        // Act
        harness.session.retry()
        runCurrent()

        // Assert
        assertEquals(expected = APP, actual = second.introduction().app)
    }

    @Test
    fun `given a shown document of revision 3, when revision 2 is reported unreadable, then it goes on`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        harness.start()
        runCurrent()
        harness.accept()
        harness.deliverScreen(revision = FIRST_REVISION)

        // Act
        harness.session.reportUnreadable(revision = STALE_REVISION)
        runCurrent()

        // Assert
        val shown = harness.showing()
        assertEquals(expected = FIRST_REVISION, actual = shown.revision)
        assertEquals(expected = DOCUMENT, actual = shown.document)
        assertFalse(actual = harness.connection.closed)
    }

    @Test
    fun `given revision 4 arriving behind revision 3, when revision 3 is reported unreadable, then 4 stays shown`() =
        runTest {
            // Arrange
            val harness = Harness(scope = this)
            harness.start(dispatcher = StandardTestDispatcher(scheduler = testScheduler))
            runCurrent()
            harness.accept()
            harness.deliverScreen(revision = FIRST_REVISION)
            harness.queueScreen(revision = NEXT_REVISION)

            // Act
            harness.session.reportUnreadable(revision = FIRST_REVISION)
            runCurrent()

            // Assert
            val shown = harness.showing()
            assertEquals(expected = NEXT_REVISION, actual = shown.revision)
            assertEquals(expected = DOCUMENT, actual = shown.document)
            assertFalse(actual = harness.connection.closed)
        }

    @Test
    fun `given a dropped report for revision 3, when revision 4 is reported unreadable, then the conversation ends`() =
        runTest {
            // Arrange
            val harness = Harness(scope = this)
            harness.start(dispatcher = StandardTestDispatcher(scheduler = testScheduler))
            runCurrent()
            harness.accept()
            harness.deliverScreen(revision = FIRST_REVISION)
            harness.queueScreen(revision = NEXT_REVISION)
            harness.session.reportUnreadable(revision = FIRST_REVISION)
            runCurrent()

            // Act
            harness.session.reportUnreadable(revision = NEXT_REVISION)
            runCurrent()

            // Assert
            assertEquals(expected = ScreenProblem.AnswerUnreadable, actual = harness.problem())
            assertTrue(actual = harness.connection.closed)
        }

    @Test
    fun `given revision 4 arriving behind 3, when 4 is reported unreadable before it shows, then 4 stays shown`() =
        runTest {
            // Arrange
            val harness = Harness(scope = this)
            harness.start(dispatcher = StandardTestDispatcher(scheduler = testScheduler))
            runCurrent()
            harness.accept()
            harness.deliverScreen(revision = FIRST_REVISION)
            harness.queueScreen(revision = NEXT_REVISION)

            // Act
            harness.session.reportUnreadable(revision = NEXT_REVISION)
            runCurrent()

            // Assert
            val shown = harness.showing()
            assertEquals(expected = NEXT_REVISION, actual = shown.revision)
            assertEquals(expected = DOCUMENT, actual = shown.document)
            assertFalse(actual = harness.connection.closed)
        }

    @Test
    fun `given a report during close, when a new conversation shows the same revision, then it keeps that screen`() =
        runTest {
            // Arrange
            val second = FakeConnection()
            lateinit var harness: Harness
            val first = FakeConnection(onClose = { harness.session.reportUnreadable(revision = FIRST_REVISION) })
            harness = Harness(scope = this, connections = mutableListOf(first, second))
            harness.start()
            runCurrent()
            harness.accept()
            harness.deliverScreen(revision = FIRST_REVISION)
            harness.handleLastFrame()
            first.end()
            runCurrent()
            harness.session.retry()
            runCurrent()
            second.deliver(message = ACCEPTED)
            runCurrent()

            // Act
            harness.deliverScreen(revision = FIRST_REVISION, on = second)

            // Assert
            val shown = harness.showing()
            assertEquals(expected = FIRST_REVISION, actual = shown.revision)
            assertEquals(expected = DOCUMENT, actual = shown.document)
            assertFalse(actual = second.closed)
        }

    @Test
    fun `given a report while the old connection closes, when the app retries, then the new conversation goes on`() =
        runTest {
            // Arrange
            val second = FakeConnection()
            lateinit var harness: Harness
            val first = FakeConnection(onClose = { harness.session.reportUnreadable(revision = FIRST_REVISION) })
            harness = Harness(scope = this, connections = mutableListOf(first, second))
            harness.start()
            runCurrent()
            harness.accept()
            harness.deliverScreen(revision = FIRST_REVISION)
            harness.handleLastFrame()
            first.end()
            runCurrent()

            // Act
            harness.session.retry()
            runCurrent()

            // Assert
            assertEquals(expected = SessionState.Connecting, actual = harness.session.state.value)
            assertFalse(actual = second.closed)
        }

    @Test
    fun `given held changed mid-reconcile, when screen is published, then changes match current held`() = runTest {
        // Arrange
        val decoding = HeldDispatcher()
        val harness = Harness(scope = this, decodingContext = decoding)
        harness.start()
        runCurrent()
        harness.accept()
        harness.deliverScreen(revision = FIRST_REVISION)
        harness.handleLastFrame()
        val updated = documentOf(
            componentNode(id = COMPONENT_ID, name = COMPONENT),
            componentNode(id = SECOND_COMPONENT_ID, name = SECOND_COMPONENT_NAME),
        )
        decoding.hold()
        harness.deliverScreen(revision = NEXT_REVISION, document = updated)
        decoding.releaseNext()

        // Act
        harness.session.reportMismatch(revision = FIRST_REVISION, component = COMPONENT)
        decoding.release()
        runCurrent()

        // Assert
        val showing = harness.showing()
        assertEquals(expected = NEXT_REVISION, actual = showing.revision)
        assertEquals(
            expected = setOf(COMPONENT_ID, SECOND_COMPONENT_ID),
            actual = showing.changes.changedComponentIds,
        )
    }
}
