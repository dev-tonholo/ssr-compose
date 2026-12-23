@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import dev.tonholo.ssrcompose.consumer.internal.document.AppliedDocument
import dev.tonholo.ssrcompose.consumer.internal.document.DocumentChanges
import dev.tonholo.ssrcompose.consumer.internal.document.DocumentReconciler
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.shownFrame
import dev.tonholo.ssrcompose.core.document.Measurement
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val CARD_ID = 2
private const val BADGE_ID = 3
private const val BADGE_NAME = "Badge"
private const val FIRST_REVISION = 1L
private const val SECOND_REVISION = 2L
private const val CARD_WIDTH = 80f
private const val CARD_HEIGHT = 40f
private const val CHANGED_HEIGHT = 50f
private const val MEASURED_HEIGHT_DP = 60f
private const val CARD_WIDTH_PX = 80
private const val CARD_HEIGHT_PX = 40
private const val MEASURED_HEIGHT_PX = 60
private const val UNIT_DENSITY = 1f

private fun emptyChanges() = DocumentChanges(
    changedNodes = emptySet(),
    changedComponentIds = emptySet(),
    leftComponentIds = emptySet(),
)

private fun cardComponent(measured: Boolean = true) = componentNode(id = CARD_ID, name = "Card").copy(
    width = CARD_WIDTH,
    height = CARD_HEIGHT,
    measured = measured,
)

private fun measuredSizesForCard(heightPx: Int = CARD_HEIGHT_PX): MeasuredSizes = MeasuredSizes().apply {
    componentMeasured(
        node = cardComponent(),
        size = IntSize(width = CARD_WIDTH_PX, height = heightPx),
        density = UNIT_DENSITY,
    )
    takeChangedIds()
}

private fun TestScope.launchPendingCollector(
    clock: BroadcastFrameClock,
    shown: AppliedDocument?,
    pending: AppliedDocument,
    changes: DocumentChanges,
    shownSizes: MeasuredSizes,
    pendingSizes: MeasuredSizes = MeasuredSizes(),
    composedIds: Set<Int> = emptySet(),
    unsettled: UnsettledComponents = UnsettledComponents(),
    batches: MutableList<List<Measurement>>,
) = backgroundScope.launch(context = clock) {
    val owners = ComponentOwners(
        shown = shown,
        latest = pending,
        shownComponentIds = composedIds,
        toPixels = Float::roundToInt,
        changedIds = pending.componentIdsDifferingFrom(shown = shown),
    )
    val collector = MeasureCollector(
        applied = pending,
        changes = changes,
        density = Density(density = UNIT_DENSITY),
        sources = MeasureSources(
            shown = shownSizes,
            pending = MeasureSources.PendingMeasurements(sizes = pendingSizes, owners = mutableStateOf(owners)),
        ),
        send = { measured -> batches += measured },
        unsettled = unsettled,
    )
    collector.collect()
}

class PendingCollectorChangesTest {
    @Test
    fun `given an asked id owned by shown, when pending collector flushes first frame, then its shown size is sent`() =
        runTest {
            // Arrange
            val card = componentNode(id = CARD_ID, name = "Card").copy(
                width = CARD_WIDTH,
                height = CARD_HEIGHT,
                measured = false,
            )
            val shown = shownFrame(revision = FIRST_REVISION, document = documentOf(card))
            val shownSizes = MeasuredSizes()
            shownSizes.componentMeasured(
                node = card,
                size = IntSize(width = CARD_WIDTH_PX, height = MEASURED_HEIGHT_PX),
                density = UNIT_DENSITY,
            )
            shownSizes.takeChangedIds()
            val clock = BroadcastFrameClock()
            val batches = mutableListOf<List<Measurement>>()
            launchPendingCollector(
                clock = clock,
                shown = shown.applied,
                pending = shown.applied,
                changes = emptyChanges(),
                shownSizes = shownSizes,
                composedIds = setOf(CARD_ID),
                batches = batches,
            )
            runCurrent()

            // Act
            clock.sendFrame(timeNanos = 0L)
            runCurrent()

            // Assert
            val expected = listOf(Measurement(id = CARD_ID, width = CARD_WIDTH, height = MEASURED_HEIGHT_DP))
            assertEquals(expected = listOf(expected), actual = batches)
        }

    @Test
    fun `given a pending size measured before first flush, when pending flushes, then it is sent`() = runTest {
        // Arrange
        val card = componentNode(id = CARD_ID, name = "Card").copy(
            width = CARD_WIDTH,
            height = CARD_HEIGHT,
            measured = true,
        )
        val pendingApplied = DocumentReconciler.reconcile(
            held = null,
            received = documentOf(card),
            density = UNIT_DENSITY,
        ).applied
        val pendingSizes = MeasuredSizes()
        pendingSizes.componentMeasured(
            node = card,
            size = IntSize(width = CARD_WIDTH_PX, height = MEASURED_HEIGHT_PX),
            density = UNIT_DENSITY,
        )
        pendingSizes.takeChangedIds()
        val clock = BroadcastFrameClock()
        val batches = mutableListOf<List<Measurement>>()
        launchPendingCollector(
            clock = clock,
            shown = null,
            pending = pendingApplied,
            changes = emptyChanges(),
            shownSizes = MeasuredSizes(),
            pendingSizes = pendingSizes,
            batches = batches,
        )
        runCurrent()

        // Act
        clock.sendFrame(timeNanos = 0L)
        runCurrent()

        // Assert
        val expected = listOf(Measurement(id = CARD_ID, width = CARD_WIDTH, height = MEASURED_HEIGHT_DP))
        assertEquals(expected = listOf(expected), actual = batches)
    }

    @Test
    fun `given a settled shown component, when pending collector flushes, then it is skipped`() = runTest {
        // Arrange
        val badge = componentNode(id = BADGE_ID, name = BADGE_NAME).copy(
            width = CARD_WIDTH,
            height = CARD_HEIGHT,
            measured = true,
        )
        val shown = shownFrame(revision = FIRST_REVISION, document = documentOf(badge))
        val shownSizes = MeasuredSizes()
        shownSizes.componentMeasured(
            node = badge,
            size = IntSize(width = CARD_WIDTH_PX, height = CARD_HEIGHT_PX),
            density = UNIT_DENSITY,
        )
        shownSizes.takeChangedIds()
        val clock = BroadcastFrameClock()
        val batches = mutableListOf<List<Measurement>>()
        launchPendingCollector(
            clock = clock,
            shown = shown.applied,
            pending = shown.applied,
            changes = emptyChanges(),
            shownSizes = shownSizes,
            composedIds = setOf(BADGE_ID),
            batches = batches,
        )
        runCurrent()

        // Act
        clock.sendFrame(timeNanos = 0L)
        runCurrent()

        // Assert
        assertEquals(expected = emptyList(), actual = batches)
    }

    @Test
    fun `given two pending revisions where shown live size changes in first, when second flushes, then it is sent`() =
        runTest {
            // Arrange
            val card = cardComponent()
            val badge = componentNode(id = BADGE_ID, name = BADGE_NAME).copy(measured = false)
            val shown = shownFrame(revision = FIRST_REVISION, document = documentOf(card))
            val shownSizes = measuredSizesForCard()
            val unsettled = UnsettledComponents()
            val firstPending = DocumentReconciler.reconcile(
                held = shown.applied,
                received = documentOf(card, badge),
                density = UNIT_DENSITY,
            )
            val clock = BroadcastFrameClock()
            val firstBatches = mutableListOf<List<Measurement>>()
            val firstJob = launchPendingCollector(
                clock = clock,
                shown = shown.applied,
                pending = firstPending.applied,
                changes = firstPending.changes,
                shownSizes = shownSizes,
                composedIds = setOf(CARD_ID),
                unsettled = unsettled,
                batches = firstBatches,
            )
            runCurrent()
            clock.sendFrame(timeNanos = 0L)
            runCurrent()
            shownSizes.componentMeasured(
                node = card,
                size = IntSize(width = CARD_WIDTH_PX, height = MEASURED_HEIGHT_PX),
                density = UNIT_DENSITY,
            )
            runCurrent()
            clock.sendFrame(timeNanos = 1L)
            runCurrent()
            firstJob.cancel()

            // Act
            val secondPending = DocumentReconciler.reconcile(
                held = firstPending.applied,
                received = documentOf(card, badge.copy(width = CHANGED_HEIGHT)),
                density = UNIT_DENSITY,
            )
            val secondBatches = mutableListOf<List<Measurement>>()
            launchPendingCollector(
                clock = clock,
                shown = shown.applied,
                pending = secondPending.applied,
                changes = secondPending.changes,
                shownSizes = shownSizes,
                composedIds = setOf(CARD_ID),
                unsettled = unsettled,
                batches = secondBatches,
            )
            runCurrent()
            clock.sendFrame(timeNanos = 2L)
            runCurrent()

            // Assert
            val expected = listOf(Measurement(id = CARD_ID, width = CARD_WIDTH, height = MEASURED_HEIGHT_DP))
            assertEquals(expected = listOf(expected), actual = firstBatches)
            assertEquals(expected = listOf(expected), actual = secondBatches)
        }

    @Test
    fun `given a report dropped at pending-to-shown handoff, when shown collector flushes, then it is sent again`() =
        runTest {
            // Arrange
            val card = cardComponent()
            val shown = shownFrame(revision = FIRST_REVISION, document = documentOf(card))
            val shownSizes = measuredSizesForCard()
            val unsettled = UnsettledComponents()
            val shownBatches = mutableListOf<List<Measurement>>()
            val shownCollector = MeasureCollector(
                density = Density(density = UNIT_DENSITY),
                sources = MeasureSources(shown = shownSizes),
                send = { measured -> shownBatches += measured },
                unsettled = unsettled,
            )
            shownCollector.show(revision = shown.revision, applied = shown.applied, changes = shown.changes)
            val clock = BroadcastFrameClock()
            val initialShownJob = backgroundScope.launch(context = clock) { shownCollector.collect() }
            runCurrent()
            clock.sendFrame(timeNanos = 0L)
            runCurrent()
            initialShownJob.cancel()
            val pending = DocumentReconciler.reconcile(
                held = shown.applied,
                received = documentOf(card, componentNode(id = BADGE_ID, name = BADGE_NAME).copy(measured = false)),
                density = UNIT_DENSITY,
            )
            val pendingBatches = mutableListOf<List<Measurement>>()
            val pendingJob = launchPendingCollector(
                clock = clock,
                shown = shown.applied,
                pending = pending.applied,
                changes = pending.changes,
                shownSizes = shownSizes,
                composedIds = setOf(CARD_ID),
                unsettled = unsettled,
                batches = pendingBatches,
            )
            runCurrent()
            clock.sendFrame(timeNanos = 1L)
            runCurrent()
            shownSizes.componentMeasured(
                node = card,
                size = IntSize(width = CARD_WIDTH_PX, height = MEASURED_HEIGHT_PX),
                density = UNIT_DENSITY,
            )
            runCurrent()
            clock.sendFrame(timeNanos = 2L)
            runCurrent()
            pendingJob.cancel()

            // Act
            val nextShown = shownFrame(revision = SECOND_REVISION, document = documentOf(card), held = pending.applied)
            shownCollector.show(revision = nextShown.revision, applied = nextShown.applied, changes = nextShown.changes)
            backgroundScope.launch(context = clock) { shownCollector.collect() }
            runCurrent()
            clock.sendFrame(timeNanos = 3L)
            runCurrent()

            // Assert
            val expected = listOf(Measurement(id = CARD_ID, width = CARD_WIDTH, height = MEASURED_HEIGHT_DP))
            assertEquals(expected = listOf(expected), actual = pendingBatches)
            assertEquals(expected = listOf(expected), actual = shownBatches)
        }

    @Test
    fun `given a changed unasked pending node whose shown size differs, when pending flushes, then it is sent`() =
        runTest {
            // Arrange
            val card = componentNode(id = CARD_ID, name = "Card").copy(
                width = CARD_WIDTH,
                height = CARD_HEIGHT,
                measured = true,
            )
            val shown = shownFrame(revision = FIRST_REVISION, document = documentOf(card))
            val shownSizes = MeasuredSizes()
            shownSizes.componentMeasured(
                node = card,
                size = IntSize(width = CARD_WIDTH_PX, height = CARD_HEIGHT_PX),
                density = UNIT_DENSITY,
            )
            shownSizes.takeChangedIds()
            val pending = DocumentReconciler.reconcile(
                held = shown.applied,
                received = documentOf(card.copy(height = CHANGED_HEIGHT)),
                density = UNIT_DENSITY,
            )
            val clock = BroadcastFrameClock()
            val batches = mutableListOf<List<Measurement>>()
            launchPendingCollector(
                clock = clock,
                shown = shown.applied,
                pending = pending.applied,
                changes = pending.changes,
                shownSizes = shownSizes,
                composedIds = setOf(CARD_ID),
                batches = batches,
            )
            runCurrent()

            // Act
            clock.sendFrame(timeNanos = 0L)
            runCurrent()

            // Assert
            val expected = listOf(Measurement(id = CARD_ID, width = CARD_WIDTH, height = CARD_HEIGHT))
            assertEquals(expected = listOf(expected), actual = batches)
        }

    @Test
    fun `given a pending doc without a shown unsettled id, when shown flushes again, then size is sent`() =
        runTest {
            // Arrange
            val card = cardComponent()
            val shown = shownFrame(revision = FIRST_REVISION, document = documentOf(card))
            val shownSizes = MeasuredSizes().apply {
                componentMeasured(
                    node = card,
                    size = IntSize(width = CARD_WIDTH_PX, height = MEASURED_HEIGHT_PX),
                    density = UNIT_DENSITY,
                )
            }
            val unsettled = UnsettledComponents()
            val shownBatches = mutableListOf<List<Measurement>>()
            val shownCollector = MeasureCollector(
                density = Density(density = UNIT_DENSITY),
                sources = MeasureSources(shown = shownSizes),
                send = { measured -> shownBatches += measured },
                unsettled = unsettled,
            )
            shownCollector.show(revision = shown.revision, applied = shown.applied, changes = shown.changes)
            val clock = BroadcastFrameClock()
            val initialShownJob = backgroundScope.launch(context = clock) { shownCollector.collect() }
            runCurrent()
            clock.sendFrame(timeNanos = 0L)
            runCurrent()
            initialShownJob.cancel()
            val pending = DocumentReconciler.reconcile(
                held = shown.applied,
                received = documentOf(componentNode(id = BADGE_ID, name = BADGE_NAME).copy(measured = false)),
                density = UNIT_DENSITY,
            )
            val pendingJob = launchPendingCollector(
                clock = clock,
                shown = shown.applied,
                pending = pending.applied,
                changes = pending.changes,
                shownSizes = shownSizes,
                composedIds = emptySet(),
                unsettled = unsettled,
                batches = mutableListOf(),
            )
            runCurrent()
            clock.sendFrame(timeNanos = 1L)
            runCurrent()
            pendingJob.cancel()

            // Act
            val nextShown = shownFrame(revision = SECOND_REVISION, document = documentOf(card), held = shown.applied)
            shownCollector.show(revision = nextShown.revision, applied = nextShown.applied, changes = nextShown.changes)
            backgroundScope.launch(context = clock) { shownCollector.collect() }
            runCurrent()
            clock.sendFrame(timeNanos = 2L)
            runCurrent()

            // Assert
            val expected = listOf(Measurement(id = CARD_ID, width = CARD_WIDTH, height = MEASURED_HEIGHT_DP))
            assertEquals(expected = listOf(expected, expected), actual = shownBatches)
        }
}
