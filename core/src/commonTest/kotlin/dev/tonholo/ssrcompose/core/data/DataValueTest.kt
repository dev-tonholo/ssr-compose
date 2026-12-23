package dev.tonholo.ssrcompose.core.data

import kotlin.test.Test
import kotlin.test.assertEquals

class DataValueTest {
    @Test
    fun `given a decimal number that is not finite, when it is made, then it is refused`() {
        // Arrange
        val numbers = listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)

        // Act
        val actual = numbers.map { number ->
            runCatching { DataValue.DecimalNumber(value = number) }.exceptionOrNull()?.let { it::class }
        }

        // Assert
        assertEquals(expected = numbers.map { IllegalArgumentException::class }, actual = actual)
    }
}
