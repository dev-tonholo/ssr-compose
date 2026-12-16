@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.tonholo.ssrcompose.consumer.testing.InHeadlessUi
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.composeAndRecompose
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.pendingFrame
import dev.tonholo.ssrcompose.core.document.Measurement
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val DENSITY = 2f
private const val NODE_ID = 2
private const val COMPONENT_NAME = "Card"
private const val MIN_WIDTH_DP = 40f
private const val MAX_WIDTH_DP = 400f
private const val MIN_HEIGHT_DP = 20f
private const val EXPECTED_MIN_WIDTH_PX = 80
private const val EXPECTED_MAX_WIDTH_PX = 800
private const val EXPECTED_MIN_HEIGHT_PX = 40
private const val PARENT_WIDTH_PX = 100
private const val PARENT_HEIGHT_PX = 60
private const val CHILD_WIDTH_PX = 150
private const val CHILD_HEIGHT_PX = 50
private const val CHILD_WIDTH_DP = 75f
private const val CHILD_HEIGHT_DP = 25f
private const val INTRINSIC_HINT_PX = 300

class MeasuredComponentTest {
    @Test
    fun `given a component with bounds, when measured, then child gets constraints and parent size wins`() =
        runTest {
            // Arrange
            val node = componentNode(id = NODE_ID, name = COMPONENT_NAME).copy(
                minWidth = MIN_WIDTH_DP,
                maxWidth = MAX_WIDTH_DP,
                minHeight = MIN_HEIGHT_DP,
                maxHeight = null,
                measured = false,
            )
            val clock = BroadcastFrameClock()
            val batches = mutableListOf<List<Measurement>>()
            val sizes = MeasuredSizes()
            val pending = pendingFrame(revision = 1L, document = documentOf(node))
            val collector = MeasureCollector(
                applied = pending.applied,
                changes = pending.changes,
                density = Density(density = DENSITY),
                sources = MeasureSources(shown = sizes),
                send = { components -> batches += components },
            )
            backgroundScope.launch(context = clock) { collector.collect() }
            runCurrent()
            val policy = measuredComponentPolicy(node = node, sizes = sizes)
            val child = FakeMeasurable { IntSize(width = CHILD_WIDTH_PX, height = CHILD_HEIGHT_PX) }
            val scope = FakeMeasureScope(density = DENSITY)

            // Act
            val result = with(policy) {
                scope.measure(
                    measurables = listOf(child),
                    constraints = Constraints.fixed(width = PARENT_WIDTH_PX, height = PARENT_HEIGHT_PX),
                )
            }
            result.placeChildren()
            runCurrent()
            clock.sendFrame(timeNanos = 0L)
            runCurrent()

            // Assert
            val expectedConstraints = Constraints(
                minWidth = EXPECTED_MIN_WIDTH_PX,
                maxWidth = EXPECTED_MAX_WIDTH_PX,
                minHeight = EXPECTED_MIN_HEIGHT_PX,
                maxHeight = Constraints.Infinity,
            )
            assertEquals(expected = listOf(expectedConstraints), actual = child.receivedConstraints)
            assertEquals(expected = PARENT_WIDTH_PX, actual = result.width)
            assertEquals(expected = PARENT_HEIGHT_PX, actual = result.height)
            assertEquals(expected = IntOffset.Zero, actual = child.placeables.single().placedAt)
            assertEquals(
                expected = listOf(listOf(Measurement(id = NODE_ID, width = CHILD_WIDTH_DP, height = CHILD_HEIGHT_DP))),
                actual = batches,
            )
        }

    @Test
    fun `given MeasuredComponent policy, when intrinsic sizes are queried, then nothing is recorded`() = runTest {
        // Arrange
        val node = componentNode(id = NODE_ID, name = COMPONENT_NAME).copy(measured = false)
        val clock = BroadcastFrameClock()
        val batches = mutableListOf<List<Measurement>>()
        val sizes = MeasuredSizes()
        val pending = pendingFrame(revision = 1L, document = documentOf(node))
        val collector = MeasureCollector(
            applied = pending.applied,
            changes = pending.changes,
            density = Density(density = DENSITY),
            sources = MeasureSources(shown = sizes),
            send = { components -> batches += components },
        )
        backgroundScope.launch(context = clock) { collector.collect() }
        runCurrent()
        val policy = measuredComponentPolicy(node = node, sizes = sizes)
        val child = FakeMeasurable { IntSize(width = CHILD_WIDTH_PX, height = CHILD_HEIGHT_PX) }
        val scope = FakeMeasureScope(density = DENSITY)

        // Act
        with(policy) {
            scope.minIntrinsicWidth(measurables = listOf(child), height = INTRINSIC_HINT_PX)
            scope.maxIntrinsicWidth(measurables = listOf(child), height = INTRINSIC_HINT_PX)
            scope.minIntrinsicHeight(measurables = listOf(child), width = INTRINSIC_HINT_PX)
            scope.maxIntrinsicHeight(measurables = listOf(child), width = INTRINSIC_HINT_PX)
        }
        runCurrent()
        clock.sendFrame(timeNanos = 0L)
        runCurrent()

        // Assert
        assertEquals(expected = emptyList(), actual = batches)
        assertEquals(expected = emptyList(), actual = child.receivedConstraints)
    }

    @Test
    fun `given a MeasuredComponent, when composed and then removed, then its id is tracked then gone`() {
        // Arrange
        val node = componentNode(id = NODE_ID, name = COMPONENT_NAME)
        val sizes = MeasuredSizes()
        var shown by mutableStateOf(value = true)
        var composedWhileShown = false
        var composedAfterRemoval = true

        // Act
        composeAndRecompose(
            content = {
                InHeadlessUi {
                    if (shown) {
                        MeasuredComponent(node = node, sizes = sizes) {}
                    }
                }
            },
            interact = { recompose ->
                composedWhileShown = NODE_ID in sizes.composedIds
                shown = false
                recompose()
                composedAfterRemoval = NODE_ID in sizes.composedIds
            },
        )

        // Assert
        assertTrue(actual = composedWhileShown)
        assertFalse(actual = composedAfterRemoval)
    }

    @Test
    fun `given multiple children, when measured, then size uses largest child bounds`() {
        // Arrange
        val node = componentNode(id = NODE_ID, name = COMPONENT_NAME)
        val policy = measuredComponentPolicy(node = node, sizes = null)
        val wideChild = FakeMeasurable { IntSize(width = CHILD_WIDTH_PX, height = EXPECTED_MIN_HEIGHT_PX) }
        val tallChild = FakeMeasurable { IntSize(width = EXPECTED_MIN_WIDTH_PX, height = CHILD_HEIGHT_PX) }
        val scope = FakeMeasureScope(density = DENSITY)

        // Act
        val result = with(policy) {
            scope.measure(measurables = listOf(wideChild, tallChild), constraints = Constraints())
        }

        // Assert
        assertEquals(expected = CHILD_WIDTH_PX, actual = result.width)
        assertEquals(expected = CHILD_HEIGHT_PX, actual = result.height)
    }

    @Test
    fun `given multiple children, when placed, then children are placed at origin`() {
        // Arrange
        val node = componentNode(id = NODE_ID, name = COMPONENT_NAME)
        val policy = measuredComponentPolicy(node = node, sizes = null)
        val wideChild = FakeMeasurable { IntSize(width = CHILD_WIDTH_PX, height = EXPECTED_MIN_HEIGHT_PX) }
        val tallChild = FakeMeasurable { IntSize(width = EXPECTED_MIN_WIDTH_PX, height = CHILD_HEIGHT_PX) }
        val scope = FakeMeasureScope(density = DENSITY)

        // Act
        val result = with(policy) {
            scope.measure(measurables = listOf(wideChild, tallChild), constraints = Constraints())
        }
        result.placeChildren()

        // Assert
        assertEquals(expected = IntOffset.Zero, actual = wideChild.placeables.single().placedAt)
        assertEquals(expected = IntOffset.Zero, actual = tallChild.placeables.single().placedAt)
    }

    @Test
    fun `given multiple children, when intrinsics are queried, then each returns the max`() {
        // Arrange
        val node = componentNode(id = NODE_ID, name = COMPONENT_NAME)
        val policy = measuredComponentPolicy(node = node, sizes = null)
        val first = FakeIntrinsicMeasurable(
            minW = EXPECTED_MIN_WIDTH_PX,
            maxW = CHILD_WIDTH_PX,
            minH = CHILD_HEIGHT_PX,
            maxH = EXPECTED_MIN_HEIGHT_PX,
        )
        val second = FakeIntrinsicMeasurable(
            minW = CHILD_WIDTH_PX,
            maxW = EXPECTED_MIN_WIDTH_PX,
            minH = EXPECTED_MIN_HEIGHT_PX,
            maxH = CHILD_HEIGHT_PX,
        )
        val children = listOf(first, second)
        val scope = FakeMeasureScope(density = DENSITY)

        // Act
        val answers = with(policy) {
            listOf(
                scope.minIntrinsicWidth(measurables = children, height = INTRINSIC_HINT_PX),
                scope.maxIntrinsicWidth(measurables = children, height = INTRINSIC_HINT_PX),
                scope.minIntrinsicHeight(measurables = children, width = INTRINSIC_HINT_PX),
                scope.maxIntrinsicHeight(measurables = children, width = INTRINSIC_HINT_PX),
            )
        }

        // Assert
        assertEquals(
            expected = listOf(CHILD_WIDTH_PX, CHILD_WIDTH_PX, CHILD_HEIGHT_PX, CHILD_HEIGHT_PX),
            actual = answers,
        )
    }
}

private class FakeIntrinsicMeasurable(
    private val minW: Int,
    private val maxW: Int,
    private val minH: Int,
    private val maxH: Int,
) : Measurable {
    override val parentData: Any? = null

    override fun measure(constraints: Constraints): Placeable =
        FakePlaceable(width = minW, height = minH)

    override fun minIntrinsicWidth(height: Int): Int = minW

    override fun maxIntrinsicWidth(height: Int): Int = maxW

    override fun minIntrinsicHeight(width: Int): Int = minH

    override fun maxIntrinsicHeight(width: Int): Int = maxH
}
