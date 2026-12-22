package dev.tonholo.ssrcompose.samples.app.harness

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val NANOS_PER_MILLI = 1_000_000L
private const val CONNECT_AT = 100L
private const val DRAW_AT = 350L

class FirstScreenTimerTest {
    private var nowMillis = 0L
    private val timer = FirstScreenTimer(nanoTime = { nowMillis * NANOS_PER_MILLI })

    @Test
    fun `given the frame of the draw among others, when asked, then the time ends where that frame ends`() {
        // Arrange
        connectAndDraw()
        frame(vsync = 340L, total = 30L)
        frame(vsync = 373L, total = 16L)

        // Act
        val millis = timer.millis()

        // Assert
        assertEquals(expected = 270.0, actual = millis)
    }

    @Test
    fun `given a loading frame before the content, when asked, then that frame does not end the time`() {
        // Arrange
        nowMillis = CONNECT_AT
        timer.onConnecting()
        frame(vsync = 110L, total = 16L)
        nowMillis = DRAW_AT
        timer.onDrawn()
        frame(vsync = 126L, total = 16L)
        frame(vsync = 345L, total = 20L)

        // Act
        val millis = timer.millis()

        // Assert
        assertEquals(expected = 265.0, actual = millis)
    }

    @Test
    fun `given a long frame that goes on after the draw, when asked, then all of it is in the time`() {
        // Arrange
        connectAndDraw()
        frame(vsync = 200L, total = 900L)

        // Act
        val millis = timer.millis()

        // Assert
        assertEquals(expected = 1_000.0, actual = millis)
    }

    @Test
    fun `given no report for the frame of the draw, when a later frame comes, then there is no time`() {
        // Arrange
        connectAndDraw()
        frame(vsync = 373L, total = 16L, dropped = 1)
        frame(vsync = 340L, total = 30L)

        // Act
        val millis = timer.millis()

        // Assert
        assertNull(actual = millis)
    }

    @Test
    fun `given a first frame past the draw that starts after it, when asked, then there is no time`() {
        // Arrange
        connectAndDraw()
        frame(vsync = 373L, total = 16L)

        // Act
        val millis = timer.millis()

        // Assert
        assertNull(actual = millis)
    }

    @Test
    fun `given reports dropped just before a frame that holds the draw, when asked, then there is no time`() {
        // Arrange
        connectAndDraw()
        frame(vsync = 345L, total = 40L, dropped = 1)

        // Act
        val millis = timer.millis()

        // Assert
        assertNull(actual = millis)
    }

    @Test
    fun `given reports dropped before the content, when the frame of the draw comes, then it ends the time`() {
        // Arrange
        connectAndDraw()
        frame(vsync = 110L, total = 16L, dropped = 1)
        frame(vsync = 340L, total = 30L)

        // Act
        val millis = timer.millis()

        // Assert
        assertEquals(expected = 270.0, actual = millis)
    }

    @Test
    fun `given a draw whose frame has not been reported, when asked, then there is no time yet`() {
        // Arrange
        connectAndDraw()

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
        nowMillis = 1_000L
        timer.onDrawn()
        frame(vsync = 340L, total = 30L)
        frame(vsync = 990L, total = 30L)

        // Act
        val millis = timer.millis()

        // Assert
        assertEquals(expected = 270.0, actual = millis)
    }

    private fun connectAndDraw() {
        nowMillis = CONNECT_AT
        timer.onConnecting()
        nowMillis = DRAW_AT
        timer.onDrawn()
    }

    private fun frame(vsync: Long, total: Long, dropped: Int = 0) = timer.onFrame(
        intendedVsyncNanos = vsync * NANOS_PER_MILLI,
        totalNanos = total * NANOS_PER_MILLI,
        dropped = dropped,
    )
}
