package dev.tonholo.ssrcompose.samples.app.harness

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val MANY_FRAMES = 36_000
private const val DROPPED_PER_FRAME = 1
private const val SLOW_FRAME_NANOS = 20_000_000L
private const val SLOW_FRAMES = 2
private val FRAME = FrameTiming(totalNanos = SLOW_FRAME_NANOS, uiNanos = 1L, renderNanos = 1L)

class FrameLogTest {
    @Test
    fun `given a memory only run, when many frames are added, then none is kept and each is counted`() {
        // Arrange
        val log = FrameLog(keepsEach = false)

        // Act
        repeat(times = MANY_FRAMES) { log.add(timing = FRAME, dropped = DROPPED_PER_FRAME) }

        // Assert
        val figures = log.figures()
        assertEquals(expected = 0, actual = log.keptCount)
        assertEquals(expected = MANY_FRAMES, actual = figures.count)
        assertNull(actual = figures.statistics)
        assertEquals(expected = MANY_FRAMES, actual = log.droppedReports)
    }

    @Test
    fun `given a normal run, when frames are added, then their times are in the statistics`() {
        // Arrange
        val log = FrameLog(keepsEach = true)

        // Act
        repeat(times = SLOW_FRAMES) { log.add(timing = FRAME, dropped = 0) }

        // Assert
        val figures = log.figures()
        assertEquals(expected = SLOW_FRAMES, actual = figures.count)
        assertEquals(expected = SLOW_FRAMES, actual = figures.statistics?.overOneFrame)
    }

    @Test
    fun `given frames so far, when cleared, then nothing is left`() {
        // Arrange
        val log = FrameLog(keepsEach = true)
        log.add(timing = FRAME, dropped = DROPPED_PER_FRAME)

        // Act
        log.clear()

        // Assert
        assertEquals(expected = 0, actual = log.figures().count)
        assertEquals(expected = 0, actual = log.droppedReports)
    }
}
