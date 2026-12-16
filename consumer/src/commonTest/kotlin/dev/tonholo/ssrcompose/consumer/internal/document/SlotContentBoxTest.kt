package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.tonholo.ssrcompose.consumer.internal.measure.FakeMeasurable
import dev.tonholo.ssrcompose.consumer.internal.measure.FakeMeasureScope
import dev.tonholo.ssrcompose.consumer.internal.measure.RECORDED_REVISION
import dev.tonholo.ssrcompose.consumer.internal.measure.RecordingCollector
import dev.tonholo.ssrcompose.consumer.internal.measure.ReportedBatch
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.document.SlotSpace
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest

private const val DENSITY = 2f
private const val NODE_ID = 2
private const val FIRST_CHILD_ID = 3
private const val SECOND_CHILD_ID = 4
private const val COMPONENT_NAME = "Section"
private const val SLOT_NAME = "content"
private const val COMPONENT_WIDTH_DP = 200f
private const val COMPONENT_HEIGHT_DP = 100f
private const val COMPONENT_WIDTH_PX = 400
private const val COMPONENT_HEIGHT_PX = 200
private const val SLOT_CONTENT_WIDTH_DP = 150f
private const val SLOT_CONTENT_HEIGHT_DP = 60f
private const val SLOT_CONTENT_WIDTH_PX = 300
private const val SLOT_CONTENT_HEIGHT_PX = 120
private const val SLOT_MIN_WIDTH_PX = 40
private const val SLOT_MAX_WIDTH_PX = 360
private const val SLOT_MIN_HEIGHT_PX = 20
private const val SLOT_MIN_WIDTH_DP = 20f
private const val SLOT_MAX_WIDTH_DP = 180f
private const val SLOT_MIN_HEIGHT_DP = 10f
private const val FIRST_BOX_X_DP = 8f
private const val FIRST_BOX_Y_DP = 4f
private const val SECOND_BOX_X_DP = 12f
private const val SECOND_BOX_Y_DP = 32f
private const val BOX_WIDTH_DP = 100f
private const val BOX_HEIGHT_DP = 24f
private const val QUERY_PX = 100
private const val SLOT_NARROW_PX = 200
private const val SLOT_SHORT_PX = 80
private const val SLOT_WIDE_PX = 500
private const val SLOT_TALL_PX = 240
private const val COPY_ORDER = 0L

private fun boxAt(id: Int, x: Float, y: Float) = DocumentNode.Box(
    id = id,
    x = x,
    y = y,
    width = BOX_WIDTH_DP,
    height = BOX_HEIGHT_DP,
    children = emptyList(),
)

/** The size in px a slot with content and no nodes takes under [constraints]. */
private fun measuredSlotSize(constraints: Constraints): IntSize {
    val content = SlotContent(width = SLOT_CONTENT_WIDTH_DP, height = SLOT_CONTENT_HEIGHT_DP, nodes = emptyList())
    val policy = slotContentBoxPolicy(content = content, onMeasured = {})
    val result = with(policy) {
        FakeMeasureScope(density = DENSITY).measure(measurables = emptyList(), constraints = constraints)
    }
    return IntSize(width = result.width, height = result.height)
}

class SlotContentBoxTest {
    @Test
    fun `given a slot with content, when measured, then it reports its space and places content at origin`() =
        runTest {
            // Arrange
            val content = SlotContent(
                width = SLOT_CONTENT_WIDTH_DP,
                height = SLOT_CONTENT_HEIGHT_DP,
                nodes = emptyList(),
            )
            val node = componentNode(id = NODE_ID, name = COMPONENT_NAME).copy(
                width = COMPONENT_WIDTH_DP,
                height = COMPONENT_HEIGHT_DP,
                measured = false,
                slots = mapOf(SLOT_NAME to content),
            )
            val recording = RecordingCollector(scope = this, nodes = listOf(node), density = DENSITY)
            val copy = SlotCopy(componentId = NODE_ID, slot = SLOT_NAME, compositionOrder = COPY_ORDER)
            val policy = slotContentBoxPolicy(
                content = content,
                onMeasured = { constraints ->
                    recording.sizes.slotMeasured(copy = copy, constraints = constraints)
                },
            )
            val child = FakeMeasurable { IntSize(width = SLOT_CONTENT_WIDTH_PX, height = SLOT_CONTENT_HEIGHT_PX) }
            val scope = FakeMeasureScope(density = DENSITY)
            val incomingConstraints = Constraints(
                minWidth = SLOT_MIN_WIDTH_PX,
                maxWidth = SLOT_MAX_WIDTH_PX,
                minHeight = SLOT_MIN_HEIGHT_PX,
                maxHeight = Constraints.Infinity,
            )

            // Act
            recording.componentMeasured(
                id = NODE_ID,
                size = IntSize(width = COMPONENT_WIDTH_PX, height = COMPONENT_HEIGHT_PX),
            )
            val result = with(policy) {
                scope.measure(measurables = listOf(child), constraints = incomingConstraints)
            }
            result.placeChildren()
            recording.sendFrame()

            // Assert
            assertEquals(expected = listOf(incomingConstraints), actual = child.receivedConstraints)
            assertEquals(expected = SLOT_CONTENT_WIDTH_PX, actual = result.width)
            assertEquals(expected = SLOT_CONTENT_HEIGHT_PX, actual = result.height)
            assertEquals(expected = IntOffset.Zero, actual = child.placeables.single().placedAt)
            val expectedSpace = SlotSpace(
                minWidth = SLOT_MIN_WIDTH_DP,
                maxWidth = SLOT_MAX_WIDTH_DP,
                minHeight = SLOT_MIN_HEIGHT_DP,
                maxHeight = null,
            )
            val expected = Measurement(
                id = NODE_ID,
                width = COMPONENT_WIDTH_DP,
                height = COMPONENT_HEIGHT_DP,
                slots = mapOf(SLOT_NAME to expectedSpace),
            )
            val batch = ReportedBatch(revision = RECORDED_REVISION, components = listOf(expected))
            assertEquals(expected = listOf(batch), actual = recording.batches)
        }

    @Test
    fun `given content larger than the app's maximum, when measured, then the slot takes the maximum`() {
        // Arrange
        val constraints = Constraints(maxWidth = SLOT_NARROW_PX, maxHeight = SLOT_SHORT_PX)

        // Act
        val size = measuredSlotSize(constraints = constraints)

        // Assert
        assertEquals(expected = IntSize(width = SLOT_NARROW_PX, height = SLOT_SHORT_PX), actual = size)
    }

    @Test
    fun `given content smaller than the app's minimum, when measured, then the slot takes the minimum`() {
        // Arrange
        val constraints = Constraints(minWidth = SLOT_WIDE_PX, minHeight = SLOT_TALL_PX)

        // Act
        val size = measuredSlotSize(constraints = constraints)

        // Assert
        assertEquals(expected = IntSize(width = SLOT_WIDE_PX, height = SLOT_TALL_PX), actual = size)
    }

    @Test
    fun `given content with a size and no nodes, when measured, then the slot takes the content's size`() {
        // Arrange
        val constraints = Constraints()

        // Act
        val size = measuredSlotSize(constraints = constraints)

        // Assert
        assertEquals(expected = IntSize(width = SLOT_CONTENT_WIDTH_PX, height = SLOT_CONTENT_HEIGHT_PX), actual = size)
    }

    @Test
    fun `given a slot with content, when each intrinsic size is asked, then it answers from the content alone`() {
        // Arrange
        val content = SlotContent(width = SLOT_CONTENT_WIDTH_DP, height = SLOT_CONTENT_HEIGHT_DP, nodes = emptyList())
        val recorded = mutableListOf<Constraints>()
        val policy = slotContentBoxPolicy(content = content, onMeasured = { constraints -> recorded += constraints })
        val children = listOf(FakeMeasurable { IntSize(width = COMPONENT_WIDTH_PX, height = COMPONENT_HEIGHT_PX) })
        val scope = FakeMeasureScope(density = DENSITY)

        // Act
        val answers = with(policy) {
            listOf(
                scope.minIntrinsicWidth(measurables = children, height = QUERY_PX),
                scope.maxIntrinsicWidth(measurables = children, height = Constraints.Infinity),
                scope.minIntrinsicHeight(measurables = children, width = QUERY_PX),
                scope.maxIntrinsicHeight(measurables = children, width = QUERY_PX),
            )
        }

        // Assert
        assertEquals(expected = emptyList(), actual = recorded)
        assertEquals(
            expected = listOf(
                SLOT_CONTENT_WIDTH_PX,
                SLOT_CONTENT_WIDTH_PX,
                SLOT_CONTENT_HEIGHT_PX,
                SLOT_CONTENT_HEIGHT_PX,
            ),
            actual = answers,
        )
    }

    @Test
    fun `given a slot's nodes, when measured, then each is fixed to the producer's box and placed there`() {
        // Arrange
        val nodes = listOf(
            boxAt(id = FIRST_CHILD_ID, x = FIRST_BOX_X_DP, y = FIRST_BOX_Y_DP),
            boxAt(id = SECOND_CHILD_ID, x = SECOND_BOX_X_DP, y = SECOND_BOX_Y_DP),
        )
        val children = nodes.map {
            FakeMeasurable { constraints -> IntSize(width = constraints.minWidth, height = constraints.minHeight) }
        }
        val scope = FakeMeasureScope(density = DENSITY)

        // Act
        val result = scope.measurePlacedNodes(
            measurables = children,
            constraints = Constraints(),
            nodes = nodes,
            width = SLOT_CONTENT_WIDTH_DP,
            height = SLOT_CONTENT_HEIGHT_DP,
        )
        result.placeChildren()

        // Assert
        val boxConstraints = Constraints.fixed(
            width = (BOX_WIDTH_DP * DENSITY).toInt(),
            height = (BOX_HEIGHT_DP * DENSITY).toInt(),
        )
        assertEquals(
            expected = listOf(listOf(boxConstraints), listOf(boxConstraints)),
            actual = children.map { child -> child.receivedConstraints.toList() },
        )
        assertEquals(
            expected = listOf(
                IntOffset(x = (FIRST_BOX_X_DP * DENSITY).toInt(), y = (FIRST_BOX_Y_DP * DENSITY).toInt()),
                IntOffset(x = (SECOND_BOX_X_DP * DENSITY).toInt(), y = (SECOND_BOX_Y_DP * DENSITY).toInt()),
            ),
            actual = children.map { child -> child.placeables.single().placedAt },
        )
    }

    @Test
    fun `given a slot with multiple children, when measured, then each child gets constraints`() {
        // Arrange
        val content = SlotContent(width = SLOT_CONTENT_WIDTH_DP, height = SLOT_CONTENT_HEIGHT_DP, nodes = emptyList())
        val policy = slotContentBoxPolicy(content = content, onMeasured = {})
        val first = FakeMeasurable { IntSize(width = SLOT_NARROW_PX, height = SLOT_SHORT_PX) }
        val second = FakeMeasurable { IntSize(width = SLOT_CONTENT_WIDTH_PX, height = SLOT_CONTENT_HEIGHT_PX) }
        val incomingConstraints = Constraints(
            minWidth = SLOT_MIN_WIDTH_PX,
            maxWidth = SLOT_MAX_WIDTH_PX,
            minHeight = SLOT_MIN_HEIGHT_PX,
            maxHeight = Constraints.Infinity,
        )
        val scope = FakeMeasureScope(density = DENSITY)

        // Act
        with(policy) {
            scope.measure(measurables = listOf(first, second), constraints = incomingConstraints)
        }

        // Assert
        assertEquals(expected = listOf(incomingConstraints), actual = first.receivedConstraints)
        assertEquals(expected = listOf(incomingConstraints), actual = second.receivedConstraints)
    }

    @Test
    fun `given a slot with multiple children, when placed, then each child is placed at origin`() {
        // Arrange
        val content = SlotContent(width = SLOT_CONTENT_WIDTH_DP, height = SLOT_CONTENT_HEIGHT_DP, nodes = emptyList())
        val policy = slotContentBoxPolicy(content = content, onMeasured = {})
        val first = FakeMeasurable { IntSize(width = SLOT_NARROW_PX, height = SLOT_SHORT_PX) }
        val second = FakeMeasurable { IntSize(width = SLOT_CONTENT_WIDTH_PX, height = SLOT_CONTENT_HEIGHT_PX) }
        val incomingConstraints = Constraints(
            minWidth = SLOT_MIN_WIDTH_PX,
            maxWidth = SLOT_MAX_WIDTH_PX,
            minHeight = SLOT_MIN_HEIGHT_PX,
            maxHeight = Constraints.Infinity,
        )
        val scope = FakeMeasureScope(density = DENSITY)

        // Act
        val result = with(policy) {
            scope.measure(measurables = listOf(first, second), constraints = incomingConstraints)
        }
        result.placeChildren()

        // Assert
        assertEquals(expected = IntOffset.Zero, actual = first.placeables.single().placedAt)
        assertEquals(expected = IntOffset.Zero, actual = second.placeables.single().placedAt)
    }
}
