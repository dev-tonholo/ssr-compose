package dev.tonholo.ssrcompose.samples.server

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

private const val DELAY_VARIABLE = "SSRCOMPOSE_SAMPLE_DELAY_MS"
private val INVALID_DELAYS = listOf("-1", "abc", "1.5", "", "${Long.MAX_VALUE}")

class SampleNetworkDelayTest {
    @Test
    fun `given no delay variable, when reading the delay, then there is none`() {
        // Arrange
        val environment = emptyMap<String, String>()

        // Act
        val delay = sampleNetworkDelay(environment::get)

        // Assert
        assertEquals(expected = Duration.ZERO, actual = delay)
    }

    @Test
    fun `given a number of milliseconds, when reading the delay, then it is that long`() {
        // Arrange
        val environment = mapOf(DELAY_VARIABLE to "150")

        // Act
        val delay = sampleNetworkDelay(environment::get)

        // Assert
        assertEquals(expected = 150.milliseconds, actual = delay)
    }

    @Test
    fun `given a wrong, negative or endless value, when reading the delay, then the error names the variable`() {
        // Arrange
        val invalidDelays = INVALID_DELAYS

        for (value in invalidDelays) {
            val environment = mapOf(DELAY_VARIABLE to value)

            // Act
            val error = assertFailsWith<IllegalArgumentException>(message = "Delay '$value' should be rejected") {
                sampleNetworkDelay(environment::get)
            }

            // Assert
            assertContains(error.message.orEmpty(), DELAY_VARIABLE)
        }
    }
}
