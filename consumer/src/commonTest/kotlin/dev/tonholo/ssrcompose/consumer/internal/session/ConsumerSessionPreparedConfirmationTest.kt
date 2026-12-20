@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.consumer.ScreenProblem
import dev.tonholo.ssrcompose.consumer.testing.ROOT_SIDE_DP
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val SHOWN_REVISION = 3L
private const val PENDING_REVISION = 4L
private const val NEXT_PENDING_REVISION = 5L
private const val NEXT_REVISION = 6L
private const val SECOND_COMPONENT_ID = 3
private const val BOX_ID = 4
private const val TEXT_ID = 5
private const val SCROLL_ID = 6
private const val SCROLL_TEXT_ID = 7
private const val TEXT_HEIGHT = 24f
private const val VIEWPORT_DP = 100f
private val MEASUREMENT = Measurement(id = COMPONENT_ID, width = 100f, height = 40f)

class ConsumerSessionPreparedConfirmationTest {
    @Test
    fun `given a pending frame held aside, when it is confirmed, then no child list is read to promote it`() = runTest {
        // Arrange
        val reads = ReadCounter()
        val harness = acceptedHarness(codec = FakeInstrumentedCodec(instrument = reads.countingBox(id = BOX_ID)))
        val document = documentOf(askedComponent(id = COMPONENT_ID), boxNode(id = BOX_ID, textNode(id = TEXT_ID)))
        harness.deliverScreen(document = document, revision = PENDING_REVISION, pending = true)
        harness.report(revision = PENDING_REVISION, MEASUREMENT)
        val readsBeforePromotion = reads.count

        // Act
        harness.session.confirmPending(revision = PENDING_REVISION)

        // Assert
        assertTrue(actual = readsBeforePromotion > 0)
        assertEquals(expected = readsBeforePromotion, actual = reads.count)
        assertTrue(actual = harness.showing().applied.componentsById.getValue(key = COMPONENT_ID).measured)
    }

    @Test
    fun `given a pending frame, when it is confirmed, then the form held with it is the one shown`() = runTest {
        // Arrange
        val harness = acceptedHarness()
        harness.deliverScreen(
            document = documentOf(askedComponent(id = COMPONENT_ID)),
            revision = PENDING_REVISION,
            pending = true,
        )
        val prepared = assertNotNull(actual = harness.session.pendingDocument.value).confirmed
        harness.report(revision = PENDING_REVISION, MEASUREMENT)

        // Act
        harness.session.confirmPending(revision = PENDING_REVISION)

        // Assert
        assertTrue(actual = prepared.componentsById.getValue(key = COMPONENT_ID).measured)
        assertSame(expected = prepared, actual = harness.showing().applied)
    }

    @Test
    fun `given a pending frame with nothing asked, when it is confirmed, then its own document is shown`() = runTest {
        // Arrange
        val harness = acceptedHarness()
        harness.deliverScreen(
            document = documentOf(componentNode(id = COMPONENT_ID, name = COMPONENT)),
            revision = PENDING_REVISION,
            pending = true,
        )
        val pending = assertNotNull(actual = harness.session.pendingDocument.value)
        harness.report(revision = PENDING_REVISION, MEASUREMENT)

        // Act
        harness.session.confirmPending(revision = PENDING_REVISION)

        // Assert
        assertSame(expected = pending.applied, actual = harness.showing().applied)
    }

    @Test
    fun `given a Screen that is not pending, when it arrives, then it is shown as received`() = runTest {
        // Arrange
        val harness = acceptedHarness()

        // Act
        harness.deliverScreen(document = documentOf(askedComponent(id = COMPONENT_ID)), revision = SHOWN_REVISION)

        // Assert
        val shown = harness.showing().applied
        assertEquals(expected = listOf(COMPONENT_ID), actual = shown.askedIds)
        assertFalse(actual = shown.componentsById.getValue(key = COMPONENT_ID).measured)
    }

    @Test
    fun `given a decoding context that is held, when a pending frame is decoded, then it is held aside prepared`() =
        runTest {
            // Arrange
            val decoding = HeldDispatcher()
            val harness = Harness(scope = this, decodingContext = decoding)
            harness.start()
            runCurrent()
            harness.accept()
            decoding.hold()
            harness.deliverScreen(
                document = documentOf(askedComponent(id = COMPONENT_ID)),
                revision = PENDING_REVISION,
                pending = true,
            )
            decoding.releaseNext()
            val pendingWhileReconciling = harness.session.pendingDocument.value

            // Act
            decoding.release()
            runCurrent()

            // Assert
            assertNull(actual = pendingWhileReconciling)
            val pending = assertNotNull(actual = harness.session.pendingDocument.value)
            assertTrue(actual = pending.confirmed.componentsById.getValue(key = COMPONENT_ID).measured)
            assertIs<SessionState.Connecting>(value = harness.session.state.value)
        }

    @Test
    fun `given the held document changed mid-reconcile, when a pending frame is held, then its form follows it`() =
        runTest {
            // Arrange
            val decoding = HeldDispatcher()
            val harness = Harness(scope = this, decodingContext = decoding)
            harness.start()
            runCurrent()
            harness.accept()
            harness.deliverScreen(
                document = documentOf(componentNode(id = COMPONENT_ID, name = COMPONENT)),
                revision = SHOWN_REVISION,
            )
            harness.handleLastFrame()
            val update = documentOf(
                componentNode(id = COMPONENT_ID, name = COMPONENT),
                askedComponent(id = SECOND_COMPONENT_ID),
            )
            decoding.hold()
            harness.deliverScreen(document = update, revision = PENDING_REVISION, pending = true)
            decoding.releaseNext()

            // Act
            harness.session.reportMismatch(revision = SHOWN_REVISION, component = COMPONENT)
            decoding.release()
            runCurrent()

            // Assert
            val pending = assertNotNull(actual = harness.session.pendingDocument.value)
            assertEquals(
                expected = setOf(COMPONENT_ID, SECOND_COMPONENT_ID),
                actual = pending.changes.changedComponentIds,
            )
            assertSame(
                expected = pending.applied.componentsById.getValue(key = COMPONENT_ID),
                actual = pending.confirmed.componentsById.getValue(key = COMPONENT_ID),
            )
            assertTrue(actual = pending.confirmed.componentsById.getValue(key = SECOND_COMPONENT_ID).measured)
        }

    @Test
    fun `given a Screen not pending that asks, when it arrives, then it reads no more than one asking nothing`() =
        runTest {
            // Arrange
            val askedReads = childReadsWhenShown(asking = true)
            val matchedControlReads = childReadsWhenShown(asking = false)

            // Act
            val extraReads = askedReads - matchedControlReads

            // Assert
            assertTrue(actual = matchedControlReads > 0)
            assertEquals(expected = 0, actual = extraReads)
        }

    @Test
    fun `given a pending frame declined, when the same document comes again as pending, then no component changed`() =
        runTest {
            // Arrange
            val harness = acceptedHarness()
            val document = documentOf(askedComponent(id = COMPONENT_ID))
            harness.deliverScreen(document = document, revision = PENDING_REVISION, pending = true)
            harness.handle(revision = PENDING_REVISION, shown = false)

            // Act
            harness.deliverScreen(document = document, revision = NEXT_PENDING_REVISION, pending = true)

            // Assert
            val pending = assertNotNull(actual = harness.session.pendingDocument.value)
            assertEquals(expected = NEXT_PENDING_REVISION, actual = pending.revision)
            assertEquals(expected = emptySet(), actual = pending.changes.changedComponentIds)
        }

    @Test
    fun `given a pending frame superseded by a newer one, when each is confirmed, then only the newer is shown`() =
        runTest {
            // Arrange
            val harness = acceptedHarness()
            val document = documentOf(askedComponent(id = COMPONENT_ID))
            harness.deliverScreen(document = document, revision = PENDING_REVISION, pending = true)
            val superseded = assertNotNull(actual = harness.session.pendingDocument.value)
            harness.deliverScreen(document = document, revision = NEXT_PENDING_REVISION, pending = true)
            val newer = assertNotNull(actual = harness.session.pendingDocument.value)
            harness.report(revision = NEXT_PENDING_REVISION, MEASUREMENT)

            // Act
            harness.session.confirmPending(revision = PENDING_REVISION)
            val shownByOlder = harness.session.state.value
            harness.session.confirmPending(revision = NEXT_PENDING_REVISION)

            // Assert
            assertIs<SessionState.Connecting>(value = shownByOlder)
            assertEquals(expected = NEXT_PENDING_REVISION, actual = harness.showing().revision)
            assertSame(expected = newer.confirmed, actual = harness.showing().applied)
            assertNotSame(illegal = superseded.confirmed, actual = harness.showing().applied)
        }

    @Test
    fun `given a problem and a pending frame, when it is confirmed, then its prepared form is shown with no retry`() =
        runTest {
            // Arrange
            val harness = acceptedHarness()
            harness.deliverUnavailable()
            harness.deliverScreen(
                document = documentOf(askedComponent(id = COMPONENT_ID)),
                revision = PENDING_REVISION,
                pending = true,
            )
            val prepared = assertNotNull(actual = harness.session.pendingDocument.value).confirmed
            harness.report(revision = PENDING_REVISION, MEASUREMENT)

            // Act
            harness.session.confirmPending(revision = PENDING_REVISION)
            harness.handle(revision = PENDING_REVISION, shown = true)

            // Assert
            assertSame(expected = prepared, actual = harness.showing().applied)
            assertFalse(actual = harness.session.offersRetry)
        }

    @Test
    fun `given a retry while a confirm waits for its report, when the report leaves, then nothing is shown`() =
        runTest {
            // Arrange
            val harness = acceptedHarness()
            harness.deliverScreen(
                document = documentOf(askedComponent(id = COMPONENT_ID)),
                revision = PENDING_REVISION,
                pending = true,
            )
            val observedStates = mutableListOf<SessionState>()
            val collector = backgroundScope.launch { harness.session.state.toList(destination = observedStates) }
            val gate = CompletableDeferred<Unit>()
            harness.connection.beforeSend = { gate.await() }
            harness.session.reportMeasurements(revision = PENDING_REVISION, components = listOf(MEASUREMENT))
            runCurrent()
            val confirming = launch { harness.session.confirmPending(revision = PENDING_REVISION) }
            runCurrent()

            // Act
            harness.session.retry()
            runCurrent()
            gate.complete(value = Unit)
            runCurrent()
            confirming.join()
            collector.cancel()

            // Assert
            assertTrue(actual = observedStates.none { state -> state is SessionState.Showing })
            assertNull(actual = harness.session.pendingDocument.value)
        }

    @Test
    fun `given a frame declined during its confirm wait, when the report leaves, then it is not shown`() =
        runTest {
            // Arrange
            val harness = acceptedHarness()
            harness.deliverScreen(
                document = documentOf(askedComponent(id = COMPONENT_ID)),
                revision = PENDING_REVISION,
                pending = true,
            )
            val gate = CompletableDeferred<Unit>()
            harness.connection.beforeSend = { gate.await() }
            harness.session.reportMeasurements(revision = PENDING_REVISION, components = listOf(MEASUREMENT))
            runCurrent()
            val confirming = launch { harness.session.confirmPending(revision = PENDING_REVISION) }
            runCurrent()

            // Act
            harness.handle(revision = PENDING_REVISION, shown = false)
            gate.complete(value = Unit)
            runCurrent()
            confirming.join()

            // Assert
            assertIs<SessionState.Connecting>(value = harness.session.state.value)
        }

    @Test
    fun `given a confirm cancelled while it waits for its report, when the report leaves, then nothing is shown`() =
        runTest {
            // Arrange
            val harness = acceptedHarness()
            harness.deliverScreen(
                document = documentOf(askedComponent(id = COMPONENT_ID)),
                revision = PENDING_REVISION,
                pending = true,
            )
            val gate = CompletableDeferred<Unit>()
            harness.connection.beforeSend = { gate.await() }
            harness.session.reportMeasurements(revision = PENDING_REVISION, components = listOf(MEASUREMENT))
            runCurrent()
            val confirming = launch { harness.session.confirmPending(revision = PENDING_REVISION) }
            runCurrent()

            assertTrue(actual = confirming.isActive)

            // Act
            confirming.cancel()
            gate.complete(value = Unit)
            runCurrent()
            confirming.join()

            // Assert
            assertIs<SessionState.Connecting>(value = harness.session.state.value)
            assertNotNull(actual = harness.session.pendingDocument.value)
        }

    @Test
    fun `given a mismatch while a confirm waits for its report, when the report leaves, then it is not shown`() =
        runTest {
            // Arrange
            val harness = acceptedHarness()
            harness.deliverScreen(
                document = documentOf(askedComponent(id = COMPONENT_ID)),
                revision = PENDING_REVISION,
                pending = true,
            )
            val gate = CompletableDeferred<Unit>()
            harness.connection.beforeSend = { gate.await() }
            harness.session.reportMeasurements(revision = PENDING_REVISION, components = listOf(MEASUREMENT))
            runCurrent()
            val confirming = launch { harness.session.confirmPending(revision = PENDING_REVISION) }
            runCurrent()

            assertTrue(actual = confirming.isActive)

            // Act
            harness.session.reportMismatch(revision = PENDING_REVISION, component = COMPONENT)
            gate.complete(value = Unit)
            runCurrent()
            confirming.join()

            // Assert
            assertEquals(expected = ScreenProblem.Mismatch(component = COMPONENT), actual = harness.problem())
            assertNull(actual = harness.session.pendingDocument.value)
        }

    @Test
    fun `given a session cancelled after it prepared a pending frame, when the result returns, then nothing is held`() =
        runTest {
            // Arrange
            val reads = ReadCounter()
            val decoding = HeldDispatcher()
            val main = HeldDispatcher()
            val harness = Harness(
                scope = this,
                decodingContext = decoding,
                mainContext = main,
                codec = FakeInstrumentedCodec(instrument = reads.countingBox(id = BOX_ID)),
            )
            val running = harness.start()
            runCurrent()
            harness.accept()
            decoding.hold()
            harness.deliverScreen(
                document = documentOf(askedComponent(id = COMPONENT_ID), boxNode(id = BOX_ID, textNode(id = TEXT_ID))),
                revision = PENDING_REVISION,
                pending = true,
            )
            decoding.releaseNext()
            val readsBeforePreparation = reads.count
            main.hold()
            decoding.releaseNext()
            val readsAfterPreparation = reads.count

            // Act
            running.cancel()
            main.release()
            decoding.release()
            runCurrent()

            // Assert
            assertTrue(actual = readsAfterPreparation > readsBeforePreparation)
            assertNull(actual = harness.session.pendingDocument.value)
            assertIs<SessionState.Connecting>(value = harness.session.state.value)
            assertTrue(
                actual = harness.connection.messagesAfterIntroduction()
                    .none { message -> message is ConsumerMessage.ScreenApplied },
            )
        }

    @Test
    fun `given a pending frame not yet answered, when another Screen arrives, then the held one stays`() =
        runTest {
            // Arrange
            val harness = acceptedHarness()
            val document = documentOf(askedComponent(id = COMPONENT_ID))
            harness.deliverScreen(document = document, revision = PENDING_REVISION, pending = true)
            val held = assertNotNull(actual = harness.session.pendingDocument.value)

            // Act
            harness.offerScreen(document = document, revision = NEXT_PENDING_REVISION, pending = true)
            runCurrent()

            // Assert
            assertSame(expected = held, actual = harness.session.pendingDocument.value)
        }

    @Test
    fun `given a confirmed frame, when a Screen changes one leaf, then every other subtree stays the shown object`() =
        runTest {
            // Arrange
            val harness = acceptedHarness()
            val scroll = scrollNode(id = SCROLL_ID, textNode(id = SCROLL_TEXT_ID))
            val box = boxNode(id = BOX_ID, textNode(id = TEXT_ID, text = "Before"))
            harness.deliverScreen(
                document = documentOf(askedComponent(id = COMPONENT_ID), box, scroll),
                revision = PENDING_REVISION,
                pending = true,
            )
            harness.report(revision = PENDING_REVISION, MEASUREMENT)
            harness.session.confirmPending(revision = PENDING_REVISION)
            val confirmed = harness.showing().applied
            val changedBox = boxNode(id = BOX_ID, textNode(id = TEXT_ID, text = "After"))

            // Act
            harness.deliverScreen(
                document = documentOf(componentNode(id = COMPONENT_ID, name = COMPONENT), changedBox, scroll),
                revision = NEXT_REVISION,
            )

            // Assert
            val next = harness.showing().applied
            assertNotSame(
                illegal = confirmed.nodesById.getValue(key = BOX_ID),
                actual = next.nodesById.getValue(key = BOX_ID),
            )
            assertSame(
                expected = confirmed.nodesById.getValue(key = COMPONENT_ID),
                actual = next.nodesById.getValue(key = COMPONENT_ID),
            )
            assertSame(
                expected = confirmed.nodesById.getValue(key = SCROLL_ID),
                actual = next.nodesById.getValue(key = SCROLL_ID),
            )
            assertSame(
                expected = confirmed.scrollIndexes.getValue(key = SCROLL_ID),
                actual = next.scrollIndexes.getValue(key = SCROLL_ID),
            )
        }
}

private fun TestScope.childReadsWhenShown(asking: Boolean): Int {
    val reads = ReadCounter()
    val harness = acceptedHarness(codec = FakeInstrumentedCodec(instrument = reads.countingBox(id = BOX_ID)))
    val component = if (asking) {
        askedComponent(id = COMPONENT_ID)
    } else {
        componentNode(id = COMPONENT_ID, name = COMPONENT)
    }
    harness.deliverScreen(
        document = documentOf(component, boxNode(id = BOX_ID, textNode(id = TEXT_ID))),
        revision = SHOWN_REVISION,
    )
    return reads.count
}

private fun askedComponent(id: Int) = componentNode(id = id, name = COMPONENT).copy(measured = false)

private fun textNode(id: Int, text: String = "Text $id") = DocumentNode.Text(
    id = id,
    x = 0f,
    y = 0f,
    width = ROOT_SIDE_DP,
    height = TEXT_HEIGHT,
    text = text,
    style = plainStyle(),
)

private fun boxNode(id: Int, vararg children: DocumentNode) = DocumentNode.Box(
    id = id,
    x = 0f,
    y = 0f,
    width = ROOT_SIDE_DP,
    height = ROOT_SIDE_DP,
    children = children.toList(),
)

private fun scrollNode(id: Int, vararg children: DocumentNode) = DocumentNode.Scroll(
    id = id,
    x = 0f,
    y = 0f,
    width = VIEWPORT_DP,
    height = VIEWPORT_DP,
    orientation = DocumentNode.Scroll.Orientation.Vertical,
    contentWidth = VIEWPORT_DP,
    contentHeight = ROOT_SIDE_DP,
    children = children.toList(),
)

private class ReadCounter {
    var count = 0

    fun countingBox(id: Int): (ScreenDocument) -> ScreenDocument = { document ->
        val root = document.root
        val counted = root.children.map { child ->
            if (child is DocumentNode.Box && child.id == id) {
                child.copy(children = FakeCountingChildren(children = child.children, counter = this))
            } else {
                child
            }
        }
        ScreenDocument(root = root.copy(children = counted))
    }
}

private class FakeCountingChildren(
    private val children: List<DocumentNode>,
    private val counter: ReadCounter,
) : AbstractList<DocumentNode>() {
    override val size: Int get() = children.size

    override fun get(index: Int): DocumentNode {
        counter.count++
        return children[index]
    }
}

private class FakeInstrumentedCodec(
    private val instrument: (ScreenDocument) -> ScreenDocument,
    private val codec: MessageCodec = MessageCodec.json(),
) : MessageCodec by codec {
    override fun decodeProducerMessage(frame: ByteArray): ProducerMessage {
        val message = codec.decodeProducerMessage(frame = frame)
        return if (message is ProducerMessage.Screen) message.copy(content = instrument(message.content)) else message
    }
}
