package dev.tonholo.ssrcompose.producer

import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Duration

class ProducerLimitsTest {
    @Test
    fun `given callbacksPerSecond below minimum, when creating ProducerLimits, then throws naming it`() {
        // Arrange & Act
        val error = assertFailsWith<IllegalArgumentException> { ProducerLimits(callbacksPerSecond = 0) }

        // Assert
        assertTrue(actual = error.message?.contains(other = "callbacksPerSecond") == true)
    }

    @Test
    fun `given measuringRounds below minimum, when creating ProducerLimits, then throws naming it`() {
        // Arrange & Act
        val error = assertFailsWith<IllegalArgumentException> { ProducerLimits(measuringRounds = -1) }

        // Assert
        assertTrue(actual = error.message?.contains(other = "measuringRounds") == true)
    }

    @Test
    fun `given measurementsPerSecond below minimum, when creating ProducerLimits, then throws naming it`() {
        // Arrange & Act
        val error = assertFailsWith<IllegalArgumentException> { ProducerLimits(measurementsPerSecond = 0) }

        // Assert
        assertTrue(actual = error.message?.contains(other = "measurementsPerSecond") == true)
    }

    @Test
    fun `given documentBytes below minimum, when creating ProducerLimits, then throws naming it`() {
        // Arrange & Act
        val error = assertFailsWith<IllegalArgumentException> { ProducerLimits(documentBytes = 0) }

        // Assert
        assertTrue(actual = error.message?.contains(other = "documentBytes") == true)
    }

    @Test
    fun `given a limit of zero, when the limits are made, then they are refused`() {
        // Arrange
        val limit = Duration.ZERO

        // Act
        val error = assertFailsWith<IllegalArgumentException> { ProducerLimits(sceneTaskLimit = limit) }

        // Assert
        assertTrue(actual = error.message?.contains(other = "sceneTaskLimit") == true)
    }
}
