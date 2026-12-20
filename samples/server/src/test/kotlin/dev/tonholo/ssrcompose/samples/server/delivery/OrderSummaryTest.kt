package dev.tonholo.ssrcompose.samples.server.delivery

import kotlin.test.Test
import kotlin.test.assertEquals

private const val SAMPLE_TOTAL_CENTS_TEXT = "$26.00"
private const val SINGLE_DIGIT_CENTS = 1405
private const val SINGLE_DIGIT_CENTS_TEXT = "$14.05"

class OrderSummaryTest {
    @Test
    fun `given the sample order, when the total is read, then it adds every line and shows in dollars`() {
        // Arrange
        val order = SampleOrder

        // Act
        val total = order.totalCents.asDollars()

        // Assert
        assertEquals(expected = SAMPLE_TOTAL_CENTS_TEXT, actual = total)
    }

    @Test
    fun `given prices with single digit cents, when formatted, then cents keep two digits`() {
        // Arrange
        val cents = SINGLE_DIGIT_CENTS

        // Act
        val text = cents.asDollars()

        // Assert
        assertEquals(expected = SINGLE_DIGIT_CENTS_TEXT, actual = text)
    }
}
