@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.consumer.ScreenProblem
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.pendingFrame
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val SHOWN_REVISION = 3L
private const val PENDING_REVISION = 4L
private const val NEXT_PENDING_REVISION = 5L
private const val EARLY_COMPONENT_ID = 3
private const val NEW_COMPONENT_ID = 4
private const val MEASURED_WIDTH = 100f
private const val MEASURED_HEIGHT = 40f

class ConsumerSessionConfirmedShowTest {
    @Test
    fun `given a pending document with a report, when confirmed, then it is promoted only after its report leaves`() =
        runTest {
            // Arrange
            val unmeasured = componentNode(id = COMPONENT_ID, name = COMPONENT).copy(measured = false)
            val document = documentOf(unmeasured)
            val harness = acceptedHarness()
            harness.deliverScreen(document = document, revision = PENDING_REVISION, pending = true)
            val gate = CompletableDeferred<Unit>()
            harness.connection.beforeSend = { gate.await() }
            val measurement = Measurement(id = COMPONENT_ID, width = MEASURED_WIDTH, height = MEASURED_HEIGHT)
            harness.session.reportMeasurements(revision = PENDING_REVISION, components = listOf(measurement))
            runCurrent()

            // Act
            val confirming = launch { harness.session.confirmPending(revision = PENDING_REVISION) }
            runCurrent()
            val stateBeforeSend = harness.session.state.value
            val pendingBeforeSend = harness.session.pendingDocument.value
            gate.complete(value = Unit)
            runCurrent()
            confirming.join()

            // Assert
            assertIs<SessionState.Connecting>(value = stateBeforeSend)
            assertNotNull(actual = pendingBeforeSend)
            assertNull(actual = harness.session.pendingDocument.value)
            val shown = harness.showing()
            assertEquals(expected = PENDING_REVISION, actual = shown.revision)
            assertTrue(actual = shown.applied.componentsById.getValue(key = COMPONENT_ID).measured)
            assertTrue(actual = shown.applied.askedIds.isEmpty())
            val sent = harness.connection.messagesAfterIntroduction().drop(n = 1)
            assertEquals(
                expected = listOf(
                    ConsumerMessage.ComponentMeasured(revision = PENDING_REVISION, components = listOf(measurement)),
                ),
                actual = sent,
            )
        }

    @Test
    fun `given a confirmed pending document, when handled as shown, then ScreenApplied shown true is sent`() = runTest {
        // Arrange
        val unmeasured = componentNode(id = COMPONENT_ID, name = COMPONENT).copy(measured = false)
        val harness = acceptedHarness()
        harness.deliverScreen(document = documentOf(unmeasured), revision = PENDING_REVISION, pending = true)
        val measurement = Measurement(id = COMPONENT_ID, width = MEASURED_WIDTH, height = MEASURED_HEIGHT)
        harness.session.reportMeasurements(revision = PENDING_REVISION, components = listOf(measurement))

        // Act
        harness.session.confirmPending(revision = PENDING_REVISION)
        harness.handle(revision = PENDING_REVISION, shown = true)

        // Assert
        val acknowledgements = harness.connection
            .messagesAfterIntroduction()
            .filterIsInstance<ConsumerMessage.ScreenApplied>()
        assertEquals(
            expected = listOf(ConsumerMessage.ScreenApplied(revision = PENDING_REVISION, shown = true)),
            actual = acknowledgements,
        )
    }

    @Test
    fun `given a pending document replaced by a problem while confirming, when sent, then it is not promoted`() =
        runTest {
            // Arrange
            val unmeasured = componentNode(id = COMPONENT_ID, name = COMPONENT).copy(measured = false)
            val harness = acceptedHarness()
            harness.deliverScreen(document = documentOf(unmeasured), revision = PENDING_REVISION, pending = true)
            val gate = CompletableDeferred<Unit>()
            harness.connection.beforeSend = { gate.await() }
            val measurement = Measurement(id = COMPONENT_ID, width = MEASURED_WIDTH, height = MEASURED_HEIGHT)
            harness.session.reportMeasurements(revision = PENDING_REVISION, components = listOf(measurement))
            runCurrent()

            // Act
            val confirming = launch { harness.session.confirmPending(revision = PENDING_REVISION) }
            runCurrent()
            harness.session.reportMismatch(revision = PENDING_REVISION, component = COMPONENT)
            gate.complete(value = Unit)
            runCurrent()
            confirming.join()

            // Assert
            assertEquals(expected = ScreenProblem.Mismatch(component = COMPONENT), actual = harness.problem())
            assertNull(actual = harness.session.pendingDocument.value)
        }

    @Test
    fun `given a pending update after a shown document, when confirmed, then it keeps joined changes`() =
        runTest {
            // Arrange
            val existing = componentNode(id = COMPONENT_ID, name = COMPONENT)
            val earlier = componentNode(id = EARLY_COMPONENT_ID, name = OTHER_COMPONENT).copy(measured = false)
            val later = componentNode(id = NEW_COMPONENT_ID, name = OTHER_COMPONENT).copy(measured = false)
            val harness = showingDocument(revision = SHOWN_REVISION)
            harness.deliverScreen(
                document = documentOf(existing, earlier),
                revision = PENDING_REVISION,
                pending = true,
            )
            harness.handle(revision = PENDING_REVISION, shown = false)
            harness.deliverScreen(
                document = documentOf(existing, earlier, later),
                revision = NEXT_PENDING_REVISION,
                pending = true,
            )
            val measurement = Measurement(id = NEW_COMPONENT_ID, width = MEASURED_WIDTH, height = MEASURED_HEIGHT)
            harness.session.reportMeasurements(revision = NEXT_PENDING_REVISION, components = listOf(measurement))

            // Act
            harness.session.confirmPending(revision = NEXT_PENDING_REVISION)

            // Assert
            val shown = harness.showing()
            assertEquals(expected = NEXT_PENDING_REVISION, actual = shown.revision)
            assertEquals(
                expected = setOf(EARLY_COMPONENT_ID, NEW_COMPONENT_ID),
                actual = shown.changes.changedComponentIds,
            )
            assertTrue(actual = shown.applied.componentsById.getValue(key = NEW_COMPONENT_ID).measured)
            assertTrue(actual = shown.applied.askedIds.isEmpty())
        }

    @Test
    fun `given a report send that throws while confirming, when confirmed, then document is never shown`() =
        runTest {
            // Arrange
            val unmeasured = componentNode(id = COMPONENT_ID, name = COMPONENT).copy(measured = false)
            val harness = acceptedHarness()
            harness.deliverScreen(document = documentOf(unmeasured), revision = PENDING_REVISION, pending = true)
            val observedStates = mutableListOf<SessionState>()
            val collector = backgroundScope.launch { harness.session.state.toList(destination = observedStates) }
            val sendGate = CompletableDeferred<Unit>()
            harness.connection.beforeSend = {
                sendGate.await()
                throw IllegalStateException("send failed")
            }
            val measurement = Measurement(id = COMPONENT_ID, width = MEASURED_WIDTH, height = MEASURED_HEIGHT)
            harness.session.reportMeasurements(revision = PENDING_REVISION, components = listOf(measurement))
            runCurrent()

            // Act
            val confirming = launch { harness.session.confirmPending(revision = PENDING_REVISION) }
            runCurrent()
            sendGate.complete(value = Unit)
            runCurrent()
            confirming.join()
            collector.cancel()

            // Assert
            assertTrue(
                actual = observedStates.none { state ->
                    state is SessionState.Showing && state.revision == PENDING_REVISION
                },
            )
            assertEquals(expected = ScreenProblem.ConnectionEnded, actual = harness.problem())
        }

    @Test
    fun `given a pending document already handled as not shown, when confirmPending runs, then it is not promoted`() =
        runTest {
            // Arrange
            val unmeasured = componentNode(id = COMPONENT_ID, name = COMPONENT).copy(measured = false)
            val harness = showingDocument(revision = SHOWN_REVISION)
            harness.deliverScreen(document = documentOf(unmeasured), revision = PENDING_REVISION, pending = true)
            val measurement = Measurement(id = COMPONENT_ID, width = MEASURED_WIDTH, height = MEASURED_HEIGHT)
            harness.session.reportMeasurements(revision = PENDING_REVISION, components = listOf(measurement))
            harness.handle(revision = PENDING_REVISION, shown = false)

            // Act
            harness.session.confirmPending(revision = PENDING_REVISION)

            // Assert
            assertEquals(expected = SHOWN_REVISION, actual = harness.showing().revision)
            assertEquals(expected = PENDING_REVISION, actual = harness.session.pendingDocument.value?.revision)
        }

    @Test
    fun `given a pending document whose report fails to send, when confirm finishes, then it is not shown`() =
        runTest {
            // Arrange
            val unmeasured = componentNode(id = COMPONENT_ID, name = COMPONENT).copy(measured = false)
            val documents = SessionDocuments(clock = testScheduler.timeSource)
            documents.holdAside(document = pendingFrame(revision = PENDING_REVISION, document = documentOf(unmeasured)))
            val measurement = Measurement(id = COMPONENT_ID, width = MEASURED_WIDTH, height = MEASURED_HEIGHT)
            documents.report(revision = PENDING_REVISION, components = listOf(measurement))
            val gate = CompletableDeferred<Unit>()
            val sender = backgroundScope.launch {
                try {
                    documents.sendReports {
                        gate.await()
                        throw IllegalStateException("send failed")
                    }
                } catch (_: IllegalStateException) {
                }
            }
            val confirming = launch { documents.confirm(revision = PENDING_REVISION) }
            runCurrent()

            // Act
            gate.complete(value = Unit)
            runCurrent()
            confirming.join()
            sender.join()

            // Assert
            assertIs<SessionState.Connecting>(value = documents.state.value)
            assertEquals(expected = PENDING_REVISION, actual = documents.pending.value?.revision)
        }

    @Test
    fun `given a report that failed before confirm starts, when confirm runs, then it is not shown`() =
        runTest {
            // Arrange
            val unmeasured = componentNode(id = COMPONENT_ID, name = COMPONENT).copy(measured = false)
            val documents = SessionDocuments(clock = testScheduler.timeSource)
            documents.holdAside(document = pendingFrame(revision = PENDING_REVISION, document = documentOf(unmeasured)))
            val measurement = Measurement(id = COMPONENT_ID, width = MEASURED_WIDTH, height = MEASURED_HEIGHT)
            documents.report(revision = PENDING_REVISION, components = listOf(measurement))
            val sender = backgroundScope.launch {
                try {
                    documents.sendReports {
                        throw IllegalStateException("send failed")
                    }
                } catch (_: IllegalStateException) {
                }
            }
            runCurrent()
            sender.join()

            // Act
            documents.confirm(revision = PENDING_REVISION)

            // Assert
            assertIs<SessionState.Connecting>(value = documents.state.value)
            assertEquals(expected = PENDING_REVISION, actual = documents.pending.value?.revision)
        }
}
