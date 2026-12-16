package dev.tonholo.ssrcompose.consumer.internal.measure

import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.document.SlotSpace
import kotlin.test.Test
import kotlin.test.assertEquals

private const val COMPONENT_ID = 2
private const val COMPONENT_NAME = "Card"
private const val GENERATION = 1L
private const val WIDTH_DP = 100f
private const val HEIGHT_DP = 40f
private const val DRIFTED_HEIGHT_DP = 60f
private const val SLOT_NAME = "content"
private const val OTHER_SLOT_NAME = "footer"
private const val SLOT_MIN_WIDTH_DP = 10f
private const val SLOT_MAX_WIDTH_DP = 200f
private const val SLOT_CHANGED_MAX_WIDTH_DP = 150f

private val SLOT_SPACE = SlotSpace(
    minWidth = SLOT_MIN_WIDTH_DP,
    maxWidth = SLOT_MAX_WIDTH_DP,
    minHeight = 0f,
    maxHeight = null,
)

private val DRIFTED_SLOT_SPACE = SLOT_SPACE.copy(maxWidth = SLOT_CHANGED_MAX_WIDTH_DP)

class StateLedComponentsTest {
    @Test
    fun `given a sent measurement matching the node slot spaces, when actual slot drifts, then it becomes state-led`() {
        // Arrange
        val changes = mutableListOf<Pair<Int, Boolean>>()
        val components = StateLedComponents(onChanged = { id, stateLed -> changes += id to stateLed })
        val node = componentNode(id = COMPONENT_ID, name = COMPONENT_NAME).copy(
            width = WIDTH_DP,
            height = HEIGHT_DP,
            measured = true,
            slots = mapOf(
                SLOT_NAME to SlotContent(width = 0f, height = 0f, space = SLOT_SPACE, nodes = emptyList()),
                OTHER_SLOT_NAME to SlotContent(width = 0f, height = 0f, space = null, nodes = emptyList()),
            ),
        )
        val sent = Measurement(
            id = COMPONENT_ID,
            width = WIDTH_DP,
            height = HEIGHT_DP,
            slots = mapOf(SLOT_NAME to SLOT_SPACE),
        )
        components.sent(measurement = sent, generation = GENERATION)

        // Act
        components.observe(node = node, generation = GENERATION) {
            sent.copy(slots = mapOf(SLOT_NAME to DRIFTED_SLOT_SPACE))
        }

        // Assert
        assertEquals(expected = listOf(COMPONENT_ID to true), actual = changes)
    }

    @Test
    fun `given a sent measurement with different slot space, when observed, then it stays non-state-led`() {
        // Arrange
        val changes = mutableListOf<Pair<Int, Boolean>>()
        val components = StateLedComponents(onChanged = { id, stateLed -> changes += id to stateLed })
        val node = componentNode(id = COMPONENT_ID, name = COMPONENT_NAME).copy(
            width = WIDTH_DP,
            height = HEIGHT_DP,
            measured = true,
            slots = mapOf(
                SLOT_NAME to SlotContent(width = 0f, height = 0f, space = DRIFTED_SLOT_SPACE, nodes = emptyList()),
            ),
        )
        val sent = Measurement(
            id = COMPONENT_ID,
            width = WIDTH_DP,
            height = HEIGHT_DP,
            slots = mapOf(SLOT_NAME to SLOT_SPACE),
        )
        components.sent(measurement = sent, generation = GENERATION)

        // Act
        components.observe(node = node, generation = GENERATION) {
            sent.copy(height = DRIFTED_HEIGHT_DP)
        }

        // Assert
        assertEquals(expected = emptyList(), actual = changes)
    }

    @Test
    fun `given a sent measurement with an extra slot not in the node, when observed, then it stays non-state-led`() {
        // Arrange
        val changes = mutableListOf<Pair<Int, Boolean>>()
        val components = StateLedComponents(onChanged = { id, stateLed -> changes += id to stateLed })
        val node = componentNode(id = COMPONENT_ID, name = COMPONENT_NAME).copy(
            width = WIDTH_DP,
            height = HEIGHT_DP,
            measured = true,
            slots = mapOf(SLOT_NAME to SlotContent(width = 0f, height = 0f, space = SLOT_SPACE, nodes = emptyList())),
        )
        val sent = Measurement(
            id = COMPONENT_ID,
            width = WIDTH_DP,
            height = HEIGHT_DP,
            slots = mapOf(SLOT_NAME to SLOT_SPACE, OTHER_SLOT_NAME to DRIFTED_SLOT_SPACE),
        )
        components.sent(measurement = sent, generation = GENERATION)

        // Act
        components.observe(node = node, generation = GENERATION) {
            sent.copy(height = DRIFTED_HEIGHT_DP)
        }

        // Assert
        assertEquals(expected = emptyList(), actual = changes)
    }
}
