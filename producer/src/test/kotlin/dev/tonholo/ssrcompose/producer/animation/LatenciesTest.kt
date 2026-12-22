package dev.tonholo.ssrcompose.producer.animation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds

private const val WAITS = 100
private const val NINETY_NINE_OF_A_HUNDRED = 0.99

class LatenciesTest {
    @Test
    fun `given times of 1 to 100 ms, when the 99th percentile is read, then it is 99 ms`() {
        // Arrange
        val times = List(size = WAITS) { index -> (WAITS - index).milliseconds }

        // Act
        val percentile = times.percentile(share = NINETY_NINE_OF_A_HUNDRED)

        // Assert
        assertEquals(expected = 99.milliseconds, actual = percentile)
    }
}
