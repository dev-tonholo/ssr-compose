package dev.tonholo.ssrcompose.consumer.internal.document

import dev.tonholo.ssrcompose.consumer.testing.emptyComponentSlots
import kotlin.test.Test
import kotlin.test.assertTrue

private const val SLOT_NAME = "content"
private const val OTHER_SLOT_NAME = "footer"

class ComponentSlotsTest {
    @Test
    fun `given a made slot copy, when another is made, then it has the higher composition order`() {
        // Arrange
        val slots = emptyComponentSlots()
        val first = slots.newCopy(slot = SLOT_NAME)

        // Act
        val second = slots.newCopy(slot = OTHER_SLOT_NAME)

        // Assert
        assertTrue(actual = second.compositionOrder > first.compositionOrder)
    }

    @Test
    fun `given two holders of one component, when one copies after the other copied twice, then its copy is newest`() {
        // Arrange
        val first = emptyComponentSlots()
        val second = emptyComponentSlots()
        first.newCopy(slot = SLOT_NAME)
        val firstNewest = first.newCopy(slot = SLOT_NAME)

        // Act
        val secondCopy = second.newCopy(slot = SLOT_NAME)

        // Assert
        assertTrue(actual = secondCopy.compositionOrder > firstNewest.compositionOrder)
    }
}
