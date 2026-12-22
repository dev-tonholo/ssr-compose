package dev.tonholo.ssrcompose.samples.app.harness

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val NANOS_PER_MILLI = 1_000_000L
private const val NANOS_WITHIN_A_MILLI = 400_000L
private const val CONNECT_AT = 100L
private const val DRAWN_FRAME = 340L

class FirstScreenTimerTest {
    private var nowMillis = 0L
    private val timer = FirstScreenTimer(nanoTime = { nowMillis * NANOS_PER_MILLI })

    @Test
    fun `given the frame of the draw among others, when asked, then the time ends where that frame ends`() {
        // Arrange
        connectAndDraw()
        frame(vsync = 110L, total = 16L)
        frame(vsync = DRAWN_FRAME, total = 30L)
        frame(vsync = 357L, total = 16L)

        // Act
        val millis = timer.millis()

        // Assert
        assertEquals(expected = 270.0, actual = millis)
    }

    @Test
    fun `given a loading frame that ends after the draw, when asked, then only the frame of the draw counts`() {
        // Arrange
        connectAndDraw()
        frame(vsync = 323L, total = 40L)
        frame(vsync = DRAWN_FRAME, total = 50L)

        // Act
        val millis = timer.millis()

        // Assert
        assertEquals(expected = 290.0, actual = millis)
    }

    @Test
    fun `given a frame that started late, when asked, then the time ends where that frame ends`() {
        // Arrange
        connectAndDraw()
        frame(vsync = DRAWN_FRAME, total = 900L, intendedVsync = 200L)

        // Act
        val millis = timer.millis()

        // Assert
        assertEquals(expected = 1_000.0, actual = millis)
    }

    @Test
    fun `given no report for the frame of the draw, when asked, then there is no time`() {
        // Arrange
        connectAndDraw()
        frame(vsync = 323L, total = 40L)
        frame(vsync = 357L, total = 16L)

        // Act
        val millis = timer.millis()

        // Assert
        assertNull(actual = millis)
    }

    @Test
    fun `given later connects and draws, when asked, then the first of each still counts`() {
        // Arrange
        connectAndDraw()
        nowMillis = 900L
        timer.onConnecting()
        timer.onDrawn(frameMillis = 990L)
        frame(vsync = DRAWN_FRAME, total = 30L)
        frame(vsync = 990L, total = 30L)

        // Act
        val millis = timer.millis()

        // Assert
        assertEquals(expected = 270.0, actual = millis)
    }

    private fun connectAndDraw() {
        nowMillis = CONNECT_AT
        timer.onConnecting()
        timer.onDrawn(frameMillis = DRAWN_FRAME)
    }

    private fun frame(vsync: Long, total: Long, intendedVsync: Long = vsync) = timer.onFrame(
        vsyncNanos = vsync * NANOS_PER_MILLI + NANOS_WITHIN_A_MILLI,
        endNanos = (intendedVsync + total) * NANOS_PER_MILLI,
    )
}
