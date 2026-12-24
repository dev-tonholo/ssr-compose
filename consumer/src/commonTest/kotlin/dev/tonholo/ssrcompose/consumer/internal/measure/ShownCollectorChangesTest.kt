package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.ui.unit.IntSize
import dev.tonholo.ssrcompose.consumer.internal.session.PendingDocument
import dev.tonholo.ssrcompose.consumer.internal.session.SessionDocuments
import dev.tonholo.ssrcompose.consumer.testing.InHeadlessUi
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.composeOnce
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.shownFrame
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.message.BuiltBytes
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest

private const val CARD_ID = 2
private const val BADGE_ID = 3
private const val BADGE_NAME = "Badge"
private const val FIRST_REVISION = 1L
private const val NEXT_REVISION = 2L
private const val AFTER_PENDING_REVISION = 3L
private const val FIRST_UPDATE_REVISION = 5L
private const val SECOND_UPDATE_REVISION = 6L
private const val MATCHING_REVISION = 7L
private const val AFTER_MATCH_REVISION = 8L
private const val CARD_WIDTH = 80f
private const val CARD_HEIGHT = 40f
private const val LOCAL_HEIGHT_DP = 60f
private const val LOCAL_HEIGHT_PX = 60
private const val CARD_WIDTH_PX = 80
private const val CARD_HEIGHT_PX = 40
private const val UNIT_DENSITY = 1f

class ShownCollectorChangesTest {
    @Test
    fun `given a report dropped on replacement, when the new revision is shown, then it is sent again`() =
        runTest {
            // Arrange
            val card = cardNode(measured = false)
            val first = shownFrame(revision = RECORDED_REVISION, document = documentOf(card))
            val documents = SessionDocuments()
            documents.replace(next = first)
            val recording = RecordingCollector(scope = this, nodes = listOf(card), density = UNIT_DENSITY) { batch ->
                documents.report(revision = batch.revision, components = batch.components)
            }
            recording.componentMeasured(id = CARD_ID, size = IntSize(width = CARD_WIDTH_PX, height = LOCAL_HEIGHT_PX))
            recording.sendFrame()

            // Act
            val next = shownFrame(revision = FIRST_UPDATE_REVISION, document = first.document, held = first.applied)
            documents.replace(next = next)
            val sent = mutableListOf<ConsumerMessage>()
            backgroundScope.launch { documents.sendReports(send = { message -> sent += message }) }
            testScheduler.runCurrent()
            recording.show(revision = FIRST_UPDATE_REVISION, card)
            recording.sendFrame()

            // Assert
            val measurement = Measurement(id = CARD_ID, width = CARD_WIDTH, height = LOCAL_HEIGHT_DP)
            assertEquals(
                expected = listOf<ConsumerMessage>(
                    ConsumerMessage.ComponentMeasured(
                        revision = FIRST_UPDATE_REVISION,
                        components = listOf(measurement),
                    ),
                ),
                actual = sent,
            )
        }

    @Test
    fun `given a state-led id, when a document without it is held pending, then its mark is kept while pending`() {
        // Arrange
        val card = cardNode()
        val badge = card.copy(id = BADGE_ID, name = BADGE_NAME)
        val documents = SessionDocuments()
        val first = shownFrame(revision = FIRST_REVISION, document = documentOf(card, badge))
        documents.replace(next = first)
        for (node in listOf(card, badge)) {
            val generation = documents.stateLed.generation()
            val sent = Measurement(id = node.id, width = CARD_WIDTH, height = CARD_HEIGHT)
            documents.stateLed.components.sent(measurement = sent, generation = generation)
            documents.stateLed.components.observe(node = node, generation = generation) {
                sent.copy(height = LOCAL_HEIGHT_DP)
            }
        }
        val withoutCard = documentOf(badge)
        val pending = shownFrame(revision = NEXT_REVISION, document = withoutCard, held = first.applied)

        // Act
        documents.holdAside(
            PendingDocument(
                revision = pending.revision,
                applied = pending.applied,
                changes = pending.changes,
                confirmed = pending.applied,
                builtBytes = BuiltBytes(screen = 0),
                changedIds = pending.applied.componentIdsDifferingFrom(shown = first.applied),
            ),
        )

        // Assert
        assertEquals(expected = setOf(CARD_ID, BADGE_ID), actual = documents.stateLed.ids)
    }

    @Test
    fun `given a state-led id left during pending, when the next document is shown, then its mark is dropped`() {
        // Arrange
        val card = cardNode()
        val badge = card.copy(id = BADGE_ID, name = BADGE_NAME)
        val documents = SessionDocuments()
        val first = shownFrame(revision = FIRST_REVISION, document = documentOf(card, badge))
        documents.replace(next = first)
        for (node in listOf(card, badge)) {
            val generation = documents.stateLed.generation()
            val sent = Measurement(id = node.id, width = CARD_WIDTH, height = CARD_HEIGHT)
            documents.stateLed.components.sent(measurement = sent, generation = generation)
            documents.stateLed.components.observe(node = node, generation = generation) {
                sent.copy(height = LOCAL_HEIGHT_DP)
            }
        }
        val withoutCard = documentOf(badge)
        val pending = shownFrame(revision = NEXT_REVISION, document = withoutCard, held = first.applied)
        documents.holdAside(
            PendingDocument(
                revision = pending.revision,
                applied = pending.applied,
                changes = pending.changes,
                confirmed = pending.applied,
                builtBytes = BuiltBytes(screen = 0),
                changedIds = pending.applied.componentIdsDifferingFrom(shown = first.applied),
            ),
        )

        // Act
        documents.replace(
            next = shownFrame(revision = AFTER_PENDING_REVISION, document = withoutCard, held = pending.applied),
        )

        // Assert
        assertEquals(expected = setOf(BADGE_ID), actual = documents.stateLed.ids)
    }

    @Test
    fun `given a settled unchanged component, when it measures again, then its new size is reported`() = runTest {
        // Arrange
        val card = cardNode()
        val recording = RecordingCollector(scope = this, nodes = listOf(card), density = UNIT_DENSITY)
        recording.componentMeasured(id = CARD_ID, size = IntSize(width = CARD_WIDTH_PX, height = CARD_HEIGHT_PX))
        recording.sendFrame()
        recording.show(revision = FIRST_UPDATE_REVISION, card)

        // Act
        recording.componentMeasured(id = CARD_ID, size = IntSize(width = CARD_WIDTH_PX, height = LOCAL_HEIGHT_PX))
        recording.sendFrame()

        // Assert
        val expected = ReportedBatch(
            revision = FIRST_UPDATE_REVISION,
            components = listOf(Measurement(id = CARD_ID, width = CARD_WIDTH, height = LOCAL_HEIGHT_DP)),
        )
        assertEquals(expected = listOf(expected), actual = recording.batches)
    }

    @Test
    fun `given an ignored measurement for a measured node, when shown revisions change, then it resends until match`() =
        runTest {
            // Arrange
            val card = cardNode()
            val badge = componentNode(id = BADGE_ID, name = BADGE_NAME)
            val recording = RecordingCollector(scope = this, nodes = listOf(card, badge), density = UNIT_DENSITY)
            recording.componentMeasured(id = CARD_ID, size = IntSize(width = CARD_WIDTH_PX, height = LOCAL_HEIGHT_PX))
            recording.sendFrame()

            // Act
            recording.show(revision = FIRST_UPDATE_REVISION, card, badge.copy(width = CARD_WIDTH))
            recording.sendFrame()
            recording.show(revision = SECOND_UPDATE_REVISION, card, badge.copy(width = CARD_HEIGHT))
            recording.sendFrame()
            val matchingCard = card.copy(height = LOCAL_HEIGHT_DP)
            recording.show(revision = MATCHING_REVISION, matchingCard, badge)
            recording.sendFrame()
            recording.show(revision = AFTER_MATCH_REVISION, matchingCard, badge.copy(width = CARD_WIDTH))
            recording.sendFrame()

            // Assert
            val measurement = Measurement(id = CARD_ID, width = CARD_WIDTH, height = LOCAL_HEIGHT_DP)
            val expected = listOf(RECORDED_REVISION, FIRST_UPDATE_REVISION, SECOND_UPDATE_REVISION).map { revision ->
                ReportedBatch(revision = revision, components = listOf(measurement))
            }
            assertEquals(expected = expected, actual = recording.batches)
        }

    @Test
    fun `given a shown document with one changed node, when applied, then its child lists are not walked`() {
        // Arrange
        val card = cardNode()
        val badge = componentNode(id = BADGE_ID, name = BADGE_NAME)
        val first = shownFrame(revision = FIRST_REVISION, document = documentOf(card, badge))
        val children = FakeCountingChildren(children = listOf(card.copy(width = CARD_HEIGHT), badge))
        val next = shownFrame(
            revision = NEXT_REVISION,
            document = first.document.copy(root = first.document.root.copy(children = children)),
            held = first.applied,
        )
        val documents = SessionDocuments()
        documents.replace(next = first)
        documents.stateLed.components.sent(
            measurement = Measurement(id = CARD_ID, width = CARD_WIDTH, height = CARD_HEIGHT),
            generation = documents.stateLed.generation(),
        )
        val readsBeforeApply = children.reads
        val sources = MeasureSources(shown = MeasuredSizes())

        // Act
        documents.replace(next = next)
        composeOnce {
            InHeadlessUi {
                rememberShownCollector(shown = next, sources = sources, enabled = false, onReport = { _, _ -> })
            }
        }

        // Assert
        assertEquals(expected = readsBeforeApply, actual = children.reads)
    }
}

private fun cardNode(measured: Boolean = true) = componentNode(id = CARD_ID, name = "Card")
    .copy(width = CARD_WIDTH, height = CARD_HEIGHT, measured = measured)

private class FakeCountingChildren(private val children: List<DocumentNode>) : AbstractList<DocumentNode>() {
    var reads = 0
        private set

    override val size: Int get() = children.size

    override fun get(index: Int): DocumentNode {
        reads++
        return children[index]
    }
}
