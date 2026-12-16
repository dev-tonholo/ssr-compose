@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import dev.tonholo.ssrcompose.consumer.internal.document.SlotCopy
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.document.SlotSpace
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

private const val DENSITY = 2f
private const val COMPONENT_ID = 2
private const val COMPONENT_NAME = "Card"
private const val SLOT_NAME = "content"
private const val SECOND_SLOT_NAME = "footer"
private const val WIDTH_DP = 100f
private const val HEIGHT_DP = 40f
private const val WIDTH_PX = 200
private const val HEIGHT_PX = 80
private const val MIN_WIDTH_PX = 20
private const val MAX_WIDTH_PX = 400
private const val MIN_HEIGHT_PX = 10
private const val MAX_HEIGHT_PX = 100
private const val OTHER_MIN_WIDTH_PX = 30
private const val OTHER_MIN_HEIGHT_PX = 16
private const val OTHER_MAX_HEIGHT_PX = 120
private const val OTHER_MAX_WIDTH_PX = 300
private const val THIRD_MAX_WIDTH_PX = 320
private const val MIN_WIDTH_DP = 10f
private const val MAX_WIDTH_DP = 200f
private const val MIN_HEIGHT_DP = 5f
private const val MAX_HEIGHT_DP = 50f
private const val OTHER_MIN_WIDTH_DP = 15f
private const val OTHER_MIN_HEIGHT_DP = 8f
private const val OTHER_MAX_HEIGHT_DP = 60f
private const val OTHER_MAX_WIDTH_DP = 150f
private const val OLDER_ORDER = 0L
private const val NEWER_ORDER = 1L

private val OLDER_COPY = SlotCopy(componentId = COMPONENT_ID, slot = SLOT_NAME, compositionOrder = OLDER_ORDER)
private val NEWER_COPY = SlotCopy(componentId = COMPONENT_ID, slot = SLOT_NAME, compositionOrder = NEWER_ORDER)
private val SECOND_COPY = SlotCopy(componentId = COMPONENT_ID, slot = SECOND_SLOT_NAME, compositionOrder = OLDER_ORDER)

private val SPACE = SlotSpace(
    minWidth = MIN_WIDTH_DP,
    maxWidth = MAX_WIDTH_DP,
    minHeight = MIN_HEIGHT_DP,
    maxHeight = MAX_HEIGHT_DP,
)

private fun slotConstraints(
    minWidth: Int = MIN_WIDTH_PX,
    maxWidth: Int = MAX_WIDTH_PX,
    minHeight: Int = MIN_HEIGHT_PX,
    maxHeight: Int = MAX_HEIGHT_PX,
) = Constraints(minWidth = minWidth, maxWidth = maxWidth, minHeight = minHeight, maxHeight = maxHeight)

/** A collector over one component the producer holds a report of, whose slot was laid out in [space]. */
private fun TestScope.measuredCollector(space: SlotSpace?): RecordingCollector {
    val node = componentNode(id = COMPONENT_ID, name = COMPONENT_NAME).copy(
        width = WIDTH_DP,
        height = HEIGHT_DP,
        measured = true,
        slots = mapOf(SLOT_NAME to SlotContent(width = 0f, height = 0f, space = space, nodes = emptyList())),
    )
    val recording = RecordingCollector(scope = this, nodes = listOf(node), density = DENSITY)
    recording.componentMeasured(id = COMPONENT_ID, size = IntSize(width = WIDTH_PX, height = HEIGHT_PX))
    return recording
}

private fun RecordingCollector.measureCopy(copy: SlotCopy, constraints: Constraints) {
    sizes.slotMeasured(copy = copy, constraints = constraints)
    sendFrame()
}

private fun RecordingCollector.removeCopy(copy: SlotCopy) {
    sizes.slotGone(copy = copy)
    sendFrame()
}

/** The slot space of each batch sent, null for a batch that leaves the slot out. */
private fun RecordingCollector.sentSpaces(): List<SlotSpace?> =
    batches.map { batch -> batch.components.single().slots[SLOT_NAME] }

class MeasureCollectorSlotTest {
    @Test
    fun `given a slot space that differs from the node only in min width, when flushed, then it is reported`() =
        runTest {
            // Arrange
            val recording = measuredCollector(space = SPACE)

            // Act
            recording.measureCopy(copy = OLDER_COPY, constraints = slotConstraints(minWidth = OTHER_MIN_WIDTH_PX))

            // Assert
            assertEquals(expected = listOf(SPACE.copy(minWidth = OTHER_MIN_WIDTH_DP)), actual = recording.sentSpaces())
        }

    @Test
    fun `given a slot space that differs from the node only in min height, when flushed, then it is reported`() =
        runTest {
            // Arrange
            val recording = measuredCollector(space = SPACE)

            // Act
            recording.measureCopy(copy = OLDER_COPY, constraints = slotConstraints(minHeight = OTHER_MIN_HEIGHT_PX))

            // Assert
            assertEquals(
                expected = listOf(SPACE.copy(minHeight = OTHER_MIN_HEIGHT_DP)),
                actual = recording.sentSpaces(),
            )
        }

    @Test
    fun `given a slot space that differs from the node only in max height, when flushed, then it is reported`() =
        runTest {
            // Arrange
            val recording = measuredCollector(space = SPACE)

            // Act
            recording.measureCopy(copy = OLDER_COPY, constraints = slotConstraints(maxHeight = OTHER_MAX_HEIGHT_PX))

            // Assert
            assertEquals(
                expected = listOf(SPACE.copy(maxHeight = OTHER_MAX_HEIGHT_DP)),
                actual = recording.sentSpaces(),
            )
        }

    @Test
    fun `given a sent slot space, when only its min width changes, then it is sent again`() = runTest {
        // Arrange
        val recording = measuredCollector(space = null)
        recording.measureCopy(copy = OLDER_COPY, constraints = slotConstraints())

        // Act
        recording.measureCopy(copy = OLDER_COPY, constraints = slotConstraints(minWidth = OTHER_MIN_WIDTH_PX))

        // Assert
        assertEquals(
            expected = listOf(SPACE, SPACE.copy(minWidth = OTHER_MIN_WIDTH_DP)),
            actual = recording.sentSpaces(),
        )
    }

    @Test
    fun `given a sent slot space, when only its min height changes, then it is sent again`() = runTest {
        // Arrange
        val recording = measuredCollector(space = null)
        recording.measureCopy(copy = OLDER_COPY, constraints = slotConstraints())

        // Act
        recording.measureCopy(copy = OLDER_COPY, constraints = slotConstraints(minHeight = OTHER_MIN_HEIGHT_PX))

        // Assert
        assertEquals(
            expected = listOf(SPACE, SPACE.copy(minHeight = OTHER_MIN_HEIGHT_DP)),
            actual = recording.sentSpaces(),
        )
    }

    @Test
    fun `given a sent slot space, when only its max height changes, then it is sent again`() = runTest {
        // Arrange
        val recording = measuredCollector(space = null)
        recording.measureCopy(copy = OLDER_COPY, constraints = slotConstraints())

        // Act
        recording.measureCopy(copy = OLDER_COPY, constraints = slotConstraints(maxHeight = OTHER_MAX_HEIGHT_PX))

        // Assert
        assertEquals(
            expected = listOf(SPACE, SPACE.copy(maxHeight = OTHER_MAX_HEIGHT_DP)),
            actual = recording.sentSpaces(),
        )
    }

    @Test
    fun `given a given slot with no space on a measured node, when it is still not shown, then nothing is sent`() =
        runTest {
            // Arrange
            val recording = measuredCollector(space = null)

            // Act
            recording.sendFrame()

            // Assert
            assertEquals(expected = emptyList(), actual = recording.batches)
        }

    @Test
    fun `given a newer copy measured before an older one, when flushed, then the older space is sent`() = runTest {
        // Arrange
        val recording = measuredCollector(space = null)
        recording.sizes.slotMeasured(
            copy = NEWER_COPY,
            constraints = slotConstraints(maxWidth = OTHER_MAX_WIDTH_PX),
        )
        recording.sizes.slotMeasured(copy = OLDER_COPY, constraints = slotConstraints())

        // Act
        recording.sendFrame()

        // Assert
        assertEquals(expected = listOf(SPACE), actual = recording.sentSpaces())
    }

    @Test
    fun `given only a newer copy in the document's space, when flushed, then nothing is sent`() = runTest {
        // Arrange
        val recording = measuredCollector(space = SPACE)
        recording.sizes.slotMeasured(
            copy = OLDER_COPY,
            constraints = slotConstraints(maxWidth = OTHER_MAX_WIDTH_PX),
        )
        recording.sizes.slotMeasured(copy = NEWER_COPY, constraints = slotConstraints())

        // Act
        recording.sendFrame()

        // Assert
        assertEquals(expected = emptyList(), actual = recording.batches)
    }

    @Test
    fun `given no copy in the document's space, when flushed, then the older space is sent`() = runTest {
        // Arrange
        val recording = measuredCollector(space = SPACE)
        recording.sizes.slotMeasured(
            copy = NEWER_COPY,
            constraints = slotConstraints(maxWidth = THIRD_MAX_WIDTH_PX),
        )
        recording.sizes.slotMeasured(
            copy = OLDER_COPY,
            constraints = slotConstraints(maxWidth = OTHER_MAX_WIDTH_PX),
        )

        // Act
        recording.sendFrame()

        // Assert
        assertEquals(expected = listOf(SPACE.copy(maxWidth = OTHER_MAX_WIDTH_DP)), actual = recording.sentSpaces())
    }

    @Test
    fun `given an older copy off the document's space only in min width, when flushed, then nothing is sent`() =
        runTest {
            // Arrange
            val recording = measuredCollector(space = SPACE)
            recording.sizes.slotMeasured(
                copy = OLDER_COPY,
                constraints = slotConstraints(minWidth = OTHER_MIN_WIDTH_PX),
            )
            recording.sizes.slotMeasured(copy = NEWER_COPY, constraints = slotConstraints())

            // Act
            recording.sendFrame()

            // Assert
            assertEquals(expected = emptyList(), actual = recording.batches)
        }

    @Test
    fun `given two copies of a slot, when the older one leaves, then the space of the other is sent`() = runTest {
        // Arrange
        val recording = measuredCollector(space = null)
        recording.measureCopy(copy = OLDER_COPY, constraints = slotConstraints())
        recording.measureCopy(copy = NEWER_COPY, constraints = slotConstraints(maxWidth = OTHER_MAX_WIDTH_PX))

        // Act
        recording.removeCopy(copy = OLDER_COPY)

        // Assert
        assertEquals(
            expected = listOf(SPACE, SPACE.copy(maxWidth = OTHER_MAX_WIDTH_DP)),
            actual = recording.sentSpaces(),
        )
    }

    @Test
    fun `given two copies of a slot, when the newer one is measured again alone, then nothing more is sent`() =
        runTest {
            // Arrange
            val recording = measuredCollector(space = null)
            recording.measureCopy(copy = OLDER_COPY, constraints = slotConstraints())
            recording.measureCopy(copy = NEWER_COPY, constraints = slotConstraints(maxWidth = OTHER_MAX_WIDTH_PX))

            // Act
            recording.measureCopy(copy = NEWER_COPY, constraints = slotConstraints(maxWidth = THIRD_MAX_WIDTH_PX))

            // Assert
            assertEquals(expected = listOf(SPACE), actual = recording.sentSpaces())
        }

    @Test
    fun `given two copies of a slot, when both leave, then the slot is left out`() = runTest {
        // Arrange
        val recording = measuredCollector(space = null)
        recording.measureCopy(copy = OLDER_COPY, constraints = slotConstraints())
        recording.measureCopy(copy = NEWER_COPY, constraints = slotConstraints())

        // Act
        recording.removeCopy(copy = NEWER_COPY)
        recording.removeCopy(copy = OLDER_COPY)

        // Assert
        assertEquals(expected = listOf(SPACE, null), actual = recording.sentSpaces())
    }

    @Test
    fun `given a copy that was never measured, when it leaves, then the measured copy's space stays`() = runTest {
        // Arrange
        val recording = measuredCollector(space = null)
        recording.measureCopy(copy = OLDER_COPY, constraints = slotConstraints())

        // Act
        recording.removeCopy(copy = NEWER_COPY)

        // Assert
        assertEquals(expected = listOf(SPACE), actual = recording.sentSpaces())
    }

    @Test
    fun `given two slots where only one differs from the node, when flushed, then both slots are reported`() =
        runTest {
            // Arrange
            val node = componentNode(id = COMPONENT_ID, name = COMPONENT_NAME).copy(
                width = WIDTH_DP,
                height = HEIGHT_DP,
                measured = true,
                slots = mapOf(
                    SLOT_NAME to SlotContent(width = 0f, height = 0f, space = SPACE, nodes = emptyList()),
                    SECOND_SLOT_NAME to SlotContent(width = 0f, height = 0f, space = SPACE, nodes = emptyList()),
                ),
            )
            val recording = RecordingCollector(scope = this, nodes = listOf(node), density = DENSITY)
            recording.componentMeasured(id = COMPONENT_ID, size = IntSize(width = WIDTH_PX, height = HEIGHT_PX))
            recording.sizes.slotMeasured(copy = OLDER_COPY, constraints = slotConstraints())

            // Act
            recording.measureCopy(copy = SECOND_COPY, constraints = slotConstraints(maxWidth = OTHER_MAX_WIDTH_PX))

            // Assert
            assertEquals(
                expected = listOf(
                    mapOf(
                        SLOT_NAME to SPACE,
                        SECOND_SLOT_NAME to SPACE.copy(maxWidth = OTHER_MAX_WIDTH_DP),
                    ),
                ),
                actual = recording.batches.map { batch -> batch.components.single().slots },
            )
        }

    @Test
    fun `given a measured node with a null slot space, when that slot is measured, then it is reported`() =
        runTest {
            // Arrange
            val recording = measuredCollector(space = null)

            // Act
            recording.measureCopy(copy = OLDER_COPY, constraints = slotConstraints())

            // Assert
            assertEquals(expected = listOf(SPACE), actual = recording.sentSpaces())
        }
}
