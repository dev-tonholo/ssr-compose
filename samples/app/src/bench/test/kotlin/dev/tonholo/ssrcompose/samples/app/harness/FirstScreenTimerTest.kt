package dev.tonholo.ssrcompose.samples.app.harness

import kotlin.test.Test
import kotlin.test.assertEquals

private const val NANOS_PER_MILLI = 1_000_000L

class FirstScreenTimerTest {
    private var nowMillis = 0L
    private val timer = FirstScreenTimer(nanoTime = { nowMillis * NANOS_PER_MILLI })

    @Test
    fun `given a connect and a draw, when asked, then the time is from the one to the other`() {
        // Arrange
        nowMillis = 100L
        timer.onConnecting()
        nowMillis = 350L
        timer.onDrawn()

        // Act
        val millis = timer.millis()

        // Assert
        assertEquals(expected = 250.0, actual = millis)
    }

    @Test
    fun `given later connects and draws, when asked, then the first of each still counts`() {
        // Arrange
        nowMillis = 100L
        timer.onConnecting()
        nowMillis = 350L
        timer.onDrawn()
        nowMillis = 900L
        timer.onConnecting()
        nowMillis = 1_000L
        timer.onDrawn()

        // Act
        val millis = timer.millis()

        // Assert
        assertEquals(expected = 250.0, actual = millis)
    }
}
