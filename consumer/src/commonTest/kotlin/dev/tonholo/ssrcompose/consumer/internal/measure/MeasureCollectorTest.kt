@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.core.document.Measurement
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val REVISION = 4L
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

private data class ReportedBatch(val revision: Long, val components: List<Measurement>)

private fun TestScope.startCollector(
    vararg components: Pair<Int, Boolean>,
    density: Float = DENSITY,
    widthDp: Float = NODE_WIDTH_DP,
    clock: BroadcastFrameClock = BroadcastFrameClock(),
): Pair<MeasureCollector, MutableList<ReportedBatch>> {
    val nodes = components.map { (id, measured) ->
        componentNode(id = id, name = if (id == FIRST_ID) FIRST_COMPONENT else SECOND_COMPONENT).copy(
            width = if (id == FIRST_ID) widthDp else SECOND_WIDTH_DP,
            height = if (id == FIRST_ID) NODE_HEIGHT_DP else SECOND_HEIGHT_DP,
            measured = measured,
        )
    }
    val batches = mutableListOf<ReportedBatch>()
    val collector = MeasureCollector(
        revision = REVISION,
        document = documentOf(*nodes.toTypedArray()),
        density = Density(density = density),
        send = { revision, measured -> batches += ReportedBatch(revision = revision, components = measured) },
    )
    backgroundScope.launch(context = clock) { collector.collect() }
    runCurrent()
    return collector to batches
}

class MeasureCollectorTest {
    @Test
    fun `given an unmeasured component, when its size is recorded, then it is reported in dp on the next frame`() =
        runTest {
            // Arrange
            val clock = BroadcastFrameClock()
            val (collector, batches) = startCollector(FIRST_ID to false, clock = clock)

            // Act
            collector.componentMeasured(
                id = FIRST_ID,
                size = IntSize(width = MATCHING_WIDTH_PX, height = MATCHING_HEIGHT_PX),
            )
            runCurrent()
            val beforeFrame = batches.toList()
            clock.sendFrame(timeNanos = 0L)
            runCurrent()

            // Assert
            assertEquals(expected = emptyList(), actual = beforeFrame)
            val expected = ReportedBatch(
                revision = REVISION,
                components = listOf(Measurement(id = FIRST_ID, width = NODE_WIDTH_DP, height = NODE_HEIGHT_DP)),
            )
            assertEquals(expected = listOf(expected), actual = batches)
        }

    @Test
    fun `given a measured component with matching pixel size, when its size is recorded, then nothing is reported`() =
        runTest {
            // Arrange
            val clock = BroadcastFrameClock()
            val (collector, batches) = startCollector(FIRST_ID to true, clock = clock)

            // Act
            collector.componentMeasured(
                id = FIRST_ID,
                size = IntSize(width = MATCHING_WIDTH_PX, height = MATCHING_HEIGHT_PX),
            )
            runCurrent()
            clock.sendFrame(timeNanos = 0L)
            runCurrent()

            // Assert
            assertEquals(expected = emptyList(), actual = batches)
        }

    @Test
    fun `given a measured component with fractional dp matching in pixels, when recorded, then nothing is reported`() =
        runTest {
            // Arrange
            val clock = BroadcastFrameClock()
            val (collector, batches) = startCollector(
                FIRST_ID to true,
                density = FRACTIONAL_DENSITY,
                widthDp = FRACTIONAL_WIDTH_DP,
                clock = clock,
            )

            // Act
            collector.componentMeasured(
                id = FIRST_ID,
                size = IntSize(width = FRACTIONAL_WIDTH_PX, height = FRACTIONAL_HEIGHT_PX),
            )
            runCurrent()
            clock.sendFrame(timeNanos = 0L)
            runCurrent()

            // Assert
            assertEquals(expected = emptyList(), actual = batches)
        }

    @Test
    fun `given a measured component with different pixel size, when recorded, then the new size is reported`() =
        runTest {
            // Arrange
            val clock = BroadcastFrameClock()
            val (collector, batches) = startCollector(FIRST_ID to true, clock = clock)

            // Act
            collector.componentMeasured(
                id = FIRST_ID,
                size = IntSize(width = MATCHING_WIDTH_PX, height = DIFFERENT_HEIGHT_PX),
            )
            runCurrent()
            clock.sendFrame(timeNanos = 0L)
            runCurrent()

            // Assert
            val expected = ReportedBatch(
                revision = REVISION,
                components = listOf(Measurement(id = FIRST_ID, width = NODE_WIDTH_DP, height = DIFFERENT_HEIGHT_DP)),
            )
            assertEquals(expected = listOf(expected), actual = batches)
        }

    @Test
    fun `given a component already reported in this revision, when recorded again, then it is skipped`() =
        runTest {
            // Arrange
            val clock = BroadcastFrameClock()
            val (collector, batches) = startCollector(FIRST_ID to false, clock = clock)
            val size = IntSize(width = MATCHING_WIDTH_PX, height = DIFFERENT_HEIGHT_PX)
            collector.componentMeasured(id = FIRST_ID, size = size)
            runCurrent()
            clock.sendFrame(timeNanos = 0L)
            runCurrent()

            // Act
            collector.componentMeasured(id = FIRST_ID, size = size)
            runCurrent()
            clock.sendFrame(timeNanos = 1L)
            runCurrent()

            // Assert
            assertEquals(expected = 1, actual = batches.size)
        }

    @Test
    fun `given a component that reported a new size, when it returns to its node size, then it is reported`() =
        runTest {
            // Arrange
            val clock = BroadcastFrameClock()
            val (collector, batches) = startCollector(FIRST_ID to true, clock = clock)
            collector.componentMeasured(
                id = FIRST_ID,
                size = IntSize(width = MATCHING_WIDTH_PX, height = DIFFERENT_HEIGHT_PX),
            )
            runCurrent()
            clock.sendFrame(timeNanos = 0L)
            runCurrent()

            // Act
            collector.componentMeasured(
                id = FIRST_ID,
                size = IntSize(width = MATCHING_WIDTH_PX, height = MATCHING_HEIGHT_PX),
            )
            runCurrent()
            clock.sendFrame(timeNanos = 1L)
            runCurrent()

            // Assert
            val expected = listOf(
                ReportedBatch(
                    revision = REVISION,
                    components = listOf(
                        Measurement(id = FIRST_ID, width = NODE_WIDTH_DP, height = DIFFERENT_HEIGHT_DP),
                    ),
                ),
                ReportedBatch(
                    revision = REVISION,
                    components = listOf(Measurement(id = FIRST_ID, width = NODE_WIDTH_DP, height = NODE_HEIGHT_DP)),
                ),
            )
            assertEquals(expected = expected, actual = batches)
        }

    @Test
    fun `given a component measured above the wire limit, when recorded, then it reports the cap without throwing`() =
        runTest {
            // Arrange
            val clock = BroadcastFrameClock()
            val (collector, batches) = startCollector(FIRST_ID to false, clock = clock)

            // Act
            collector.componentMeasured(
                id = FIRST_ID,
                size = IntSize(width = OVERSIZED_WIDTH_PX, height = MATCHING_HEIGHT_PX),
            )
            runCurrent()
            clock.sendFrame(timeNanos = 0L)
            runCurrent()

            // Assert
            val expected = ReportedBatch(
                revision = REVISION,
                components = listOf(Measurement(id = FIRST_ID, width = WIRE_CAP_DP, height = NODE_HEIGHT_DP)),
            )
            assertEquals(expected = listOf(expected), actual = batches)
        }

    @Test
    fun `given an oversized component already reported, when recorded again, then it is skipped`() = runTest {
        // Arrange
        val clock = BroadcastFrameClock()
        val (collector, batches) = startCollector(FIRST_ID to false, clock = clock)
        val oversized = IntSize(width = OVERSIZED_WIDTH_PX, height = MATCHING_HEIGHT_PX)
        collector.componentMeasured(id = FIRST_ID, size = oversized)
        runCurrent()
        clock.sendFrame(timeNanos = 0L)
        runCurrent()

        // Act
        collector.componentMeasured(id = FIRST_ID, size = oversized)
        runCurrent()
        clock.sendFrame(timeNanos = 1L)
        runCurrent()

        // Assert
        assertEquals(expected = 1, actual = batches.size)
    }

    @Test
    fun `given multiple components measured in one frame, when the next frame starts, then one batch is sent`() =
        runTest {
            // Arrange
            val clock = BroadcastFrameClock()
            val (collector, batches) = startCollector(FIRST_ID to false, SECOND_ID to false, clock = clock)

            // Act
            collector.componentMeasured(
                id = FIRST_ID,
                size = IntSize(width = MATCHING_WIDTH_PX, height = MATCHING_HEIGHT_PX),
            )
            collector.componentMeasured(
                id = SECOND_ID,
                size = IntSize(width = SECOND_WIDTH_PX, height = SECOND_HEIGHT_PX),
            )
            runCurrent()
            clock.sendFrame(timeNanos = 0L)
            runCurrent()

            // Assert
            val expected = ReportedBatch(
                revision = REVISION,
                components = listOf(
                    Measurement(id = FIRST_ID, width = NODE_WIDTH_DP, height = NODE_HEIGHT_DP),
                    Measurement(id = SECOND_ID, width = SECOND_WIDTH_DP, height = SECOND_HEIGHT_DP),
                ),
            )
            assertEquals(expected = listOf(expected), actual = batches)
            assertFalse(actual = clock.hasAwaiters)
        }
}
