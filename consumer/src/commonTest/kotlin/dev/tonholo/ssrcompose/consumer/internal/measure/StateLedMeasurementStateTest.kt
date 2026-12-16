package dev.tonholo.ssrcompose.consumer.internal.measure

import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.composeAndRecompose
import dev.tonholo.ssrcompose.core.document.Measurement
import kotlin.test.Test
import kotlin.test.assertEquals

private const val FIRST_ID = 2
private const val SECOND_ID = 3
private const val COMPONENT_NAME = "Card"
private const val GENERATION = 1L
private const val WIDTH_DP = 100f
private const val HEIGHT_DP = 40f
private const val DRIFTED_HEIGHT_DP = 60f

class StateLedMeasurementStateTest {
    @Test
    fun `given two ownership changes, when ids is read, then both ids are present`() {
        // Arrange
        val state = StateLedMeasurementState()
        markStateLed(state = state, id = FIRST_ID)
        markStateLed(state = state, id = SECOND_ID)

        // Act
        val actual = state.ids

        // Assert
        assertEquals(expected = setOf(FIRST_ID, SECOND_ID), actual = actual)
    }

    @Test
    fun `given two ownership changes, when one is removed, then ids contains only the remaining id`() {
        // Arrange
        val state = StateLedMeasurementState()
        markStateLed(state = state, id = FIRST_ID)
        markStateLed(state = state, id = SECOND_ID)

        // Act
        state.components.forget(leftIds = setOf(FIRST_ID))
        val actual = state.ids

        // Assert
        assertEquals(expected = setOf(SECOND_ID), actual = actual)
    }

    @Test
    fun `given ids read earlier, when an id is removed, then the set read earlier still holds it`() {
        // Arrange
        val state = StateLedMeasurementState()
        markStateLed(state = state, id = FIRST_ID)
        markStateLed(state = state, id = SECOND_ID)
        val readEarlier = state.ids

        // Act
        state.components.forget(leftIds = setOf(FIRST_ID))

        // Assert
        assertEquals(expected = setOf(FIRST_ID, SECOND_ID), actual = readEarlier)
    }

    @Test
    fun `given a composition reading ids, when ownership changes, then it recomposes`() {
        // Arrange
        val state = StateLedMeasurementState()
        var compositions = 0

        composeAndRecompose(
            content = {
                compositions++
                state.ids
            },
        ) { recompose ->
            // Act
            markStateLed(state = state, id = FIRST_ID)
            recompose()

            // Assert
            assertEquals(expected = 2, actual = compositions)
        }
    }

    @Test
    fun `given a composition reading ids, when ownership changes, then recomposition observes the new ids`() {
        // Arrange
        val state = StateLedMeasurementState()
        var observed = emptySet<Int>()

        composeAndRecompose(
            content = {
                observed = state.ids
            },
        ) { recompose ->
            // Act
            markStateLed(state = state, id = FIRST_ID)
            recompose()

            // Assert
            assertEquals(expected = setOf(FIRST_ID), actual = observed)
        }
    }

    private fun markStateLed(state: StateLedMeasurementState, id: Int) {
        val node = componentNode(id = id, name = COMPONENT_NAME).copy(
            width = WIDTH_DP,
            height = HEIGHT_DP,
            measured = true,
        )
        val sent = Measurement(id = id, width = WIDTH_DP, height = HEIGHT_DP)
        state.components.sent(measurement = sent, generation = GENERATION)
        state.components.observe(node = node, generation = GENERATION) {
            sent.copy(height = DRIFTED_HEIGHT_DP)
        }
    }
}
