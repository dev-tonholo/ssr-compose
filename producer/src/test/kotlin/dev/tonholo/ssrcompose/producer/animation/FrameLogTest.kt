package dev.tonholo.ssrcompose.producer.animation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource.Monotonic.markNow

class FrameLogTest {
    @Test
    fun `given two screens, when the window ends, then both gaps end at the same moment`() {
        // Arrange
        val log = FrameLog()
        val [early, late] = List(size = 2) { log.join() }
        val start = markNow()
        log.start(at = start)
        early.rendered(at = start + 10.milliseconds)
        late.rendered(at = start + 40.milliseconds)
        late.rendered(at = start + 90.milliseconds)

        // Act
        val frames = log.stop(at = start + 100.milliseconds)

        // Assert
        val expected = listOf(
            ScreenFrames(count = 1, longestGap = 90.milliseconds),
            ScreenFrames(count = 2, longestGap = 50.milliseconds),
        )
        assertEquals(expected = expected, actual = frames)
    }

    @Test
    fun `given frames before the start and after the end, when a window is read, then it holds neither`() {
        // Arrange
        val log = FrameLog()
        val screen = log.join()
        val start = markNow()
        screen.rendered(at = start)
        log.start(at = start + 10.milliseconds)
        log.stop(at = start + 20.milliseconds)
        screen.rendered(at = start + 30.milliseconds)
        log.start(at = start + 40.milliseconds)

        // Act
        val frames = log.stop(at = start + 50.milliseconds)

        // Assert
        assertEquals(expected = listOf(ScreenFrames(count = 0, longestGap = 10.milliseconds)), actual = frames)
    }
}
