@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import dev.tonholo.ssrcompose.consumer.internal.document.SlotCopy
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.document.SlotSpace
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val DENSITY = 2f
private const val FRACTIONAL_DENSITY = 2.625f
private const val FRACTIONAL_WIDTH_DP = 379.4f
private const val FRACTIONAL_WIDTH_PX = 996
private const val FRACTIONAL_HEIGHT_PX = 105
private const val FIRST_ID = 2
private const val SECOND_ID = 3
private const val NODE_WIDTH_DP = 100f
private const val NODE_HEIGHT_DP = 40f
private const val MATCHING_WIDTH_PX = 200
private const val MATCHING_HEIGHT_PX = 80
private const val DIFFERENT_HEIGHT_PX = 120
private const val DIFFERENT_HEIGHT_DP = 60f
private const val SECOND_WIDTH_DP = 50f
private const val SECOND_HEIGHT_DP = 25f
private const val SECOND_WIDTH_PX = 100
private const val SECOND_HEIGHT_PX = 50
private const val OVERSIZED_WIDTH_PX = 300_000
private const val WIRE_CAP_DP = 100_000f
private const val FIRST_COMPONENT = "Card"
private const val SECOND_COMPONENT = "Badge"
private const val SLOT_NAME = "content"
private const val SLOT_MIN_WIDTH_PX = 20
private const val SLOT_MAX_WIDTH_PX = 400
private const val SLOT_MIN_HEIGHT_PX = 10
private const val SLOT_MIN_WIDTH_DP = 10f
private const val SLOT_MAX_WIDTH_DP = 200f
private const val SLOT_MIN_HEIGHT_DP = 5f
private const val SLOT_CHANGED_MAX_WIDTH_PX = 300
private const val SLOT_CHANGED_MAX_WIDTH_DP = 150f
private const val SECOND_SLOT_NAME = "footer"
private const val OVERSIZED_SLOT_SIDE_PX = 250_000
private const val LARGER_OVERSIZED_SLOT_SIDE_PX = 260_000

private const val CONTENT_ORDER = 0L
private const val FOOTER_ORDER = 1L
private val CONTENT_COPY = SlotCopy(componentId = FIRST_ID, slot = SLOT_NAME, compositionOrder = CONTENT_ORDER)
private val FOOTER_COPY = SlotCopy(componentId = FIRST_ID, slot = SECOND_SLOT_NAME, compositionOrder = FOOTER_ORDER)

private fun TestScope.startCollector(
    vararg components: Pair<Int, Boolean>,
    density: Float = DENSITY,
    widthDp: Float = NODE_WIDTH_DP,
): RecordingCollector {
    val nodes = components.map { (id, measured) ->
        componentNode(id = id, name = if (id == FIRST_ID) FIRST_COMPONENT else SECOND_COMPONENT).copy(
            width = if (id == FIRST_ID) widthDp else SECOND_WIDTH_DP,
            height = if (id == FIRST_ID) NODE_HEIGHT_DP else SECOND_HEIGHT_DP,
            measured = measured,
        )
    }
    return RecordingCollector(scope = this, nodes = nodes, density = density)
}

private fun TestScope.startCollectorShowing(space: SlotSpace): RecordingCollector {
    val node = componentNode(id = FIRST_ID, name = FIRST_COMPONENT).copy(
        width = NODE_WIDTH_DP,
        height = NODE_HEIGHT_DP,
        measured = true,
        slots = mapOf(SLOT_NAME to SlotContent(width = 0f, height = 0f, space = space, nodes = emptyList())),
    )
    return RecordingCollector(scope = this, nodes = listOf(node), density = DENSITY)
}

class MeasureCollectorTest {
    @Test
    fun `given an unmeasured component, when its size is recorded, then it is reported in dp on the next frame`() =
        runTest {
            // Arrange
            val recording = startCollector(FIRST_ID to false)
            val (collector, batches) = recording

            // Act
            collector.componentMeasured(
                id = FIRST_ID,
                size = IntSize(width = MATCHING_WIDTH_PX, height = MATCHING_HEIGHT_PX),
            )
            runCurrent()
            val beforeFrame = batches.toList()
            recording.sendFrame()

            // Assert
            assertEquals(expected = emptyList(), actual = beforeFrame)
            val expected = ReportedBatch(
                revision = RECORDED_REVISION,
                components = listOf(Measurement(id = FIRST_ID, width = NODE_WIDTH_DP, height = NODE_HEIGHT_DP)),
            )
            assertEquals(expected = listOf(expected), actual = batches)
        }

    @Test
    fun `given a measured component with matching pixel size, when its size is recorded, then nothing is reported`() =
        runTest {
            // Arrange
            val recording = startCollector(FIRST_ID to true)
            val (collector, batches) = recording

            // Act
            collector.componentMeasured(
                id = FIRST_ID,
                size = IntSize(width = MATCHING_WIDTH_PX, height = MATCHING_HEIGHT_PX),
            )
            recording.sendFrame()

            // Assert
            assertEquals(expected = emptyList(), actual = batches)
        }

    @Test
    fun `given a measured component with fractional dp matching in pixels, when recorded, then nothing is reported`() =
        runTest {
            // Arrange
            val recording = startCollector(
                FIRST_ID to true,
                density = FRACTIONAL_DENSITY,
                widthDp = FRACTIONAL_WIDTH_DP,
            )
            val (collector, batches) = recording

            // Act
            collector.componentMeasured(
                id = FIRST_ID,
                size = IntSize(width = FRACTIONAL_WIDTH_PX, height = FRACTIONAL_HEIGHT_PX),
            )
            recording.sendFrame()

            // Assert
            assertEquals(expected = emptyList(), actual = batches)
        }

    @Test
    fun `given a measured component with different pixel size, when recorded, then the new size is reported`() =
        runTest {
            // Arrange
            val recording = startCollector(FIRST_ID to true)
            val (collector, batches) = recording

            // Act
            collector.componentMeasured(
                id = FIRST_ID,
                size = IntSize(width = MATCHING_WIDTH_PX, height = DIFFERENT_HEIGHT_PX),
            )
            recording.sendFrame()

            // Assert
            val expected = ReportedBatch(
                revision = RECORDED_REVISION,
                components = listOf(Measurement(id = FIRST_ID, width = NODE_WIDTH_DP, height = DIFFERENT_HEIGHT_DP)),
            )
            assertEquals(expected = listOf(expected), actual = batches)
        }

    @Test
    fun `given a component already reported in this revision, when recorded again, then it is skipped`() =
        runTest {
            // Arrange
            val recording = startCollector(FIRST_ID to false)
            val (collector, batches) = recording
            val size = IntSize(width = MATCHING_WIDTH_PX, height = DIFFERENT_HEIGHT_PX)
            collector.componentMeasured(id = FIRST_ID, size = size)
            recording.sendFrame()

            // Act
            collector.componentMeasured(id = FIRST_ID, size = size)
            recording.sendFrame()

            // Assert
            assertEquals(expected = 1, actual = batches.size)
        }

    @Test
    fun `given a component that reported a new size, when it returns to its node size, then it is reported`() =
        runTest {
            // Arrange
            val recording = startCollector(FIRST_ID to true)
            val (collector, batches) = recording
            collector.componentMeasured(
                id = FIRST_ID,
                size = IntSize(width = MATCHING_WIDTH_PX, height = DIFFERENT_HEIGHT_PX),
            )
            recording.sendFrame()

            // Act
            collector.componentMeasured(
                id = FIRST_ID,
                size = IntSize(width = MATCHING_WIDTH_PX, height = MATCHING_HEIGHT_PX),
            )
            recording.sendFrame()

            // Assert
            val expected = listOf(
                ReportedBatch(
                    revision = RECORDED_REVISION,
                    components = listOf(
                        Measurement(id = FIRST_ID, width = NODE_WIDTH_DP, height = DIFFERENT_HEIGHT_DP),
                    ),
                ),
                ReportedBatch(
                    revision = RECORDED_REVISION,
                    components = listOf(Measurement(id = FIRST_ID, width = NODE_WIDTH_DP, height = NODE_HEIGHT_DP)),
                ),
            )
            assertEquals(expected = expected, actual = batches)
        }

    @Test
    fun `given a component measured above the wire limit, when recorded, then it reports the cap without throwing`() =
        runTest {
            // Arrange
            val recording = startCollector(FIRST_ID to false)
            val (collector, batches) = recording

            // Act
            collector.componentMeasured(
                id = FIRST_ID,
                size = IntSize(width = OVERSIZED_WIDTH_PX, height = MATCHING_HEIGHT_PX),
            )
            recording.sendFrame()

            // Assert
            val expected = ReportedBatch(
                revision = RECORDED_REVISION,
                components = listOf(Measurement(id = FIRST_ID, width = WIRE_CAP_DP, height = NODE_HEIGHT_DP)),
            )
            assertEquals(expected = listOf(expected), actual = batches)
        }

    @Test
    fun `given an oversized component already reported, when recorded again, then it is skipped`() = runTest {
        // Arrange
        val recording = startCollector(FIRST_ID to false)
            val (collector, batches) = recording
        val oversized = IntSize(width = OVERSIZED_WIDTH_PX, height = MATCHING_HEIGHT_PX)
        collector.componentMeasured(id = FIRST_ID, size = oversized)
        recording.sendFrame()

        // Act
        collector.componentMeasured(id = FIRST_ID, size = oversized)
        recording.sendFrame()

        // Assert
        assertEquals(expected = 1, actual = batches.size)
    }

    @Test
    fun `given multiple components measured in one frame, when the next frame starts, then one batch is sent`() =
        runTest {
            // Arrange
            val recording = startCollector(FIRST_ID to false, SECOND_ID to false)
            val (collector, batches) = recording

            // Act
            collector.componentMeasured(
                id = FIRST_ID,
                size = IntSize(width = MATCHING_WIDTH_PX, height = MATCHING_HEIGHT_PX),
            )
            collector.componentMeasured(
                id = SECOND_ID,
                size = IntSize(width = SECOND_WIDTH_PX, height = SECOND_HEIGHT_PX),
            )
            recording.sendFrame()

            // Assert
            val expected = ReportedBatch(
                revision = RECORDED_REVISION,
                components = listOf(
                    Measurement(id = FIRST_ID, width = NODE_WIDTH_DP, height = NODE_HEIGHT_DP),
                    Measurement(id = SECOND_ID, width = SECOND_WIDTH_DP, height = SECOND_HEIGHT_DP),
                ),
            )
            assertEquals(expected = listOf(expected), actual = batches)
            assertFalse(actual = recording.isAwaitingFrame)
        }

    @Test
    fun `given slot spaces above the wire cap, when flushed, then each of their sides is reported at the cap`() =
        runTest {
            // Arrange
            val recording = startCollector(FIRST_ID to false)
            val (collector, batches) = recording
            val tooWide = Constraints(
                minWidth = OVERSIZED_SLOT_SIDE_PX,
                maxWidth = OVERSIZED_SLOT_SIDE_PX,
                minHeight = SLOT_MIN_HEIGHT_PX,
                maxHeight = Constraints.Infinity,
            )
            val tooTall = Constraints(
                minWidth = SLOT_MIN_WIDTH_PX,
                maxWidth = Constraints.Infinity,
                minHeight = OVERSIZED_SLOT_SIDE_PX,
                maxHeight = OVERSIZED_SLOT_SIDE_PX,
            )

            // Act
            collector.componentMeasured(
                id = FIRST_ID,
                size = IntSize(width = MATCHING_WIDTH_PX, height = MATCHING_HEIGHT_PX),
            )
            collector.slotMeasured(copy = CONTENT_COPY, constraints = tooWide)
            collector.slotMeasured(copy = FOOTER_COPY, constraints = tooTall)
            recording.sendFrame()

            // Assert
            val expected = mapOf(
                SLOT_NAME to SlotSpace(
                    minWidth = WIRE_CAP_DP,
                    maxWidth = WIRE_CAP_DP,
                    minHeight = SLOT_MIN_HEIGHT_DP,
                    maxHeight = null,
                ),
                SECOND_SLOT_NAME to SlotSpace(
                    minWidth = SLOT_MIN_WIDTH_DP,
                    maxWidth = null,
                    minHeight = WIRE_CAP_DP,
                    maxHeight = WIRE_CAP_DP,
                ),
            )
            assertEquals(expected = expected, actual = batches.single().components.single().slots)
        }

    @Test
    fun `given a sent capped slot space, when a larger one caps to the same, then nothing more is sent`() =
        runTest {
            // Arrange
            val recording = startCollector(FIRST_ID to false)
            val (collector, batches) = recording
            collector.componentMeasured(
                id = FIRST_ID,
                size = IntSize(width = MATCHING_WIDTH_PX, height = MATCHING_HEIGHT_PX),
            )
            collector.slotMeasured(
                copy = CONTENT_COPY,
                constraints = Constraints(maxWidth = OVERSIZED_SLOT_SIDE_PX),
            )
            recording.sendFrame()

            // Act
            collector.slotMeasured(
                copy = CONTENT_COPY,
                constraints = Constraints(maxWidth = LARGER_OVERSIZED_SLOT_SIDE_PX),
            )
            recording.sendFrame()

            // Assert
            assertEquals(expected = 1, actual = batches.size)
        }

    @Test
    fun `given a sent slot space, when only that space changes, then the new space is sent`() =
        runTest {
            // Arrange
            val recording = startCollector(FIRST_ID to false)
            val (collector, batches) = recording
            collector.componentMeasured(
                id = FIRST_ID,
                size = IntSize(width = MATCHING_WIDTH_PX, height = MATCHING_HEIGHT_PX),
            )
            collector.slotMeasured(
                copy = CONTENT_COPY,
                constraints = Constraints(maxWidth = SLOT_MAX_WIDTH_PX),
            )
            recording.sendFrame()

            // Act
            collector.slotMeasured(
                copy = CONTENT_COPY,
                constraints = Constraints(maxWidth = SLOT_CHANGED_MAX_WIDTH_PX),
            )
            recording.sendFrame()

            // Assert
            assertEquals(
                expected = listOf(SLOT_MAX_WIDTH_DP, SLOT_CHANGED_MAX_WIDTH_DP),
                actual = batches.map { batch -> batch.components.single().slots[SLOT_NAME]?.maxWidth },
            )
        }

    @Test
    fun `given an unmeasured component with a measured slot, when recorded, then the slot space is reported`() =
        runTest {
            // Arrange
            val recording = startCollector(FIRST_ID to false)
            val (collector, batches) = recording
            val constraints = Constraints(
                minWidth = SLOT_MIN_WIDTH_PX,
                maxWidth = SLOT_MAX_WIDTH_PX,
                minHeight = SLOT_MIN_HEIGHT_PX,
                maxHeight = Constraints.Infinity,
            )

            // Act
            collector.componentMeasured(
                id = FIRST_ID,
                size = IntSize(width = MATCHING_WIDTH_PX, height = MATCHING_HEIGHT_PX),
            )
            collector.slotMeasured(copy = CONTENT_COPY, constraints = constraints)
            recording.sendFrame()

            // Assert
            val expectedSpace = SlotSpace(
                minWidth = SLOT_MIN_WIDTH_DP,
                maxWidth = SLOT_MAX_WIDTH_DP,
                minHeight = SLOT_MIN_HEIGHT_DP,
                maxHeight = null,
            )
            val expected = ReportedBatch(
                revision = RECORDED_REVISION,
                components = listOf(
                    Measurement(
                        id = FIRST_ID,
                        width = NODE_WIDTH_DP,
                        height = NODE_HEIGHT_DP,
                        slots = mapOf(SLOT_NAME to expectedSpace),
                    ),
                ),
            )
            assertEquals(expected = listOf(expected), actual = batches)
        }

    @Test
    fun `given a measured component with matching slot space in pixels, when recorded, then nothing is reported`() =
        runTest {
            // Arrange
            val space = SlotSpace(
                minWidth = SLOT_MIN_WIDTH_DP,
                maxWidth = SLOT_MAX_WIDTH_DP,
                minHeight = SLOT_MIN_HEIGHT_DP,
                maxHeight = null,
            )
            val recording = startCollectorShowing(space = space)
            val (collector, batches) = recording
            val constraints = Constraints(
                minWidth = SLOT_MIN_WIDTH_PX,
                maxWidth = SLOT_MAX_WIDTH_PX,
                minHeight = SLOT_MIN_HEIGHT_PX,
                maxHeight = Constraints.Infinity,
            )

            // Act
            collector.componentMeasured(
                id = FIRST_ID,
                size = IntSize(width = MATCHING_WIDTH_PX, height = MATCHING_HEIGHT_PX),
            )
            collector.slotMeasured(copy = CONTENT_COPY, constraints = constraints)
            recording.sendFrame()

            // Assert
            assertEquals(expected = emptyList(), actual = batches)
        }

    @Test
    fun `given a measured component with different slot space, when recorded, then the new space is reported`() =
        runTest {
            // Arrange
            val space = SlotSpace(
                minWidth = SLOT_MIN_WIDTH_DP,
                maxWidth = SLOT_MAX_WIDTH_DP,
                minHeight = SLOT_MIN_HEIGHT_DP,
                maxHeight = null,
            )
            val recording = startCollectorShowing(space = space)
            val (collector, batches) = recording
            val changedConstraints = Constraints(
                minWidth = SLOT_MIN_WIDTH_PX,
                maxWidth = SLOT_CHANGED_MAX_WIDTH_PX,
                minHeight = SLOT_MIN_HEIGHT_PX,
                maxHeight = Constraints.Infinity,
            )

            // Act
            collector.componentMeasured(
                id = FIRST_ID,
                size = IntSize(width = MATCHING_WIDTH_PX, height = MATCHING_HEIGHT_PX),
            )
            collector.slotMeasured(copy = CONTENT_COPY, constraints = changedConstraints)
            recording.sendFrame()

            // Assert
            val expectedSpace = SlotSpace(
                minWidth = SLOT_MIN_WIDTH_DP,
                maxWidth = SLOT_CHANGED_MAX_WIDTH_DP,
                minHeight = SLOT_MIN_HEIGHT_DP,
                maxHeight = null,
            )
            val expected = ReportedBatch(
                revision = RECORDED_REVISION,
                components = listOf(
                    Measurement(
                        id = FIRST_ID,
                        width = NODE_WIDTH_DP,
                        height = NODE_HEIGHT_DP,
                        slots = mapOf(SLOT_NAME to expectedSpace),
                    ),
                ),
            )
            assertEquals(expected = listOf(expected), actual = batches)
        }

    @Test
    fun `given a measured component with a slot space, when no slot is measured, then the slot is left out`() =
        runTest {
            // Arrange
            val space = SlotSpace(
                minWidth = SLOT_MIN_WIDTH_DP,
                maxWidth = SLOT_MAX_WIDTH_DP,
                minHeight = SLOT_MIN_HEIGHT_DP,
                maxHeight = null,
            )
            val recording = startCollectorShowing(space = space)
            val (collector, batches) = recording

            // Act
            collector.componentMeasured(
                id = FIRST_ID,
                size = IntSize(width = MATCHING_WIDTH_PX, height = MATCHING_HEIGHT_PX),
            )
            recording.sendFrame()

            // Assert
            val expected = ReportedBatch(
                revision = RECORDED_REVISION,
                components = listOf(Measurement(id = FIRST_ID, width = NODE_WIDTH_DP, height = NODE_HEIGHT_DP)),
            )
            assertEquals(expected = listOf(expected), actual = batches)
        }

    @Test
    fun `given a component with a reported slot, when slotGone is called, then the slot is left out`() =
        runTest {
            // Arrange
            val recording = startCollector(FIRST_ID to false)
            val (collector, batches) = recording
            val constraints = Constraints(
                minWidth = SLOT_MIN_WIDTH_PX,
                maxWidth = SLOT_MAX_WIDTH_PX,
                minHeight = SLOT_MIN_HEIGHT_PX,
                maxHeight = Constraints.Infinity,
            )
            collector.componentMeasured(
                id = FIRST_ID,
                size = IntSize(width = MATCHING_WIDTH_PX, height = MATCHING_HEIGHT_PX),
            )
            collector.slotMeasured(copy = CONTENT_COPY, constraints = constraints)
            recording.sendFrame()

            // Act
            collector.slotGone(copy = CONTENT_COPY)
            recording.sendFrame()

            // Assert
            assertEquals(expected = 2, actual = batches.size)
            val expected = ReportedBatch(
                revision = RECORDED_REVISION,
                components = listOf(Measurement(id = FIRST_ID, width = NODE_WIDTH_DP, height = NODE_HEIGHT_DP)),
            )
            assertEquals(expected = expected, actual = batches.last())
        }

    @Test
    fun `given a replacement collector over stored sizes, when B changes and A is reused, then A is still sent`() =
        runTest {
            // Arrange
            val sizes = MeasuredSizes()
            val clock = BroadcastFrameClock()
            val nodeA = unmeasuredNode(
                id = FIRST_ID,
                name = FIRST_COMPONENT,
                width = NODE_WIDTH_DP,
                height = NODE_HEIGHT_DP,
            )
            val nodeB = unmeasuredNode(
                id = SECOND_ID,
                name = SECOND_COMPONENT,
                width = SECOND_WIDTH_DP,
                height = SECOND_HEIGHT_DP,
            )
            val firstCollector = MeasureCollector(
                revision = RECORDED_REVISION,
                document = documentOf(nodeA),
                density = Density(density = DENSITY),
                sizes = sizes,
                send = { _, _ -> },
            )
            val firstJob = backgroundScope.launch(context = clock) { firstCollector.collect() }
            runCurrent()
            sizes.componentMeasured(
                id = FIRST_ID,
                size = IntSize(width = MATCHING_WIDTH_PX, height = MATCHING_HEIGHT_PX),
            )
            firstJob.cancel()
            firstCollector.close()

            val batches = mutableListOf<ReportedBatch>()
            val nextRevision = RECORDED_REVISION + 1L
            val secondCollector = MeasureCollector(
                revision = nextRevision,
                document = documentOf(nodeA, nodeB),
                density = Density(density = DENSITY),
                sizes = sizes,
                send = { revision, measured -> batches += ReportedBatch(revision = revision, components = measured) },
            )
            backgroundScope.launch(context = clock) { secondCollector.collect() }
            runCurrent()

            // Act
            sizes.componentMeasured(id = SECOND_ID, size = IntSize(width = SECOND_WIDTH_PX, height = SECOND_HEIGHT_PX))
            runCurrent()
            clock.sendFrame(timeNanos = 0L)
            runCurrent()

            // Assert
            val expected = ReportedBatch(
                revision = nextRevision,
                components = listOf(
                    Measurement(id = FIRST_ID, width = NODE_WIDTH_DP, height = NODE_HEIGHT_DP),
                    Measurement(id = SECOND_ID, width = SECOND_WIDTH_DP, height = SECOND_HEIGHT_DP),
                ),
            )
            assertEquals(expected = listOf(expected), actual = batches)
        }
}

private fun unmeasuredNode(id: Int, name: String, width: Float, height: Float) =
    componentNode(id = id, name = name).copy(width = width, height = height, measured = false)
