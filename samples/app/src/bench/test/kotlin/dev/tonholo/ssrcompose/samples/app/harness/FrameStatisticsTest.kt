package dev.tonholo.ssrcompose.samples.app.harness

import kotlin.test.Test
import kotlin.test.assertEquals

private const val NANOS_PER_MILLI = 1_000_000L

class FrameStatisticsTest {
    @Test
    fun `given frames of 10, 20 and 40 ms, when summarised, then it counts the frames over 16 point 7 and 33 ms`() {
        // Arrange
        val frames = listOf(10L, 20L, 40L).map { frame(totalMillis = it) }

        // Act
        val statistics = frameStatistics(frames = frames)

        // Assert
        assertEquals(expected = 3, actual = statistics.frames)
        assertEquals(expected = 2, actual = statistics.overOneFrame)
        assertEquals(expected = 1, actual = statistics.overTwoFrames)
    }

    @Test
    fun `given twenty frames, when summarised, then p95 is the nineteenth and max is the twentieth`() {
        // Arrange
        val frames = (1L..20L).map { frame(totalMillis = it) }

        // Act
        val statistics = frameStatistics(frames = frames)

        // Assert
        assertEquals(expected = 10.0, actual = statistics.totalP50Millis)
        assertEquals(expected = 19.0, actual = statistics.totalP95Millis)
        assertEquals(expected = 20.0, actual = statistics.totalMaxMillis)
    }

    @Test
    fun `given frames with different ui and render parts, when summarised, then each part has its own percentiles`() {
        // Arrange
        val frames = listOf(
            frame(totalMillis = 30, uiMillis = 20, renderMillis = 10),
            frame(totalMillis = 40, uiMillis = 30, renderMillis = 10),
            frame(totalMillis = 50, uiMillis = 10, renderMillis = 40),
        )

        // Act
        val statistics = frameStatistics(frames = frames)

        // Assert
        assertEquals(expected = 20.0, actual = statistics.uiP50Millis)
        assertEquals(expected = 30.0, actual = statistics.uiP95Millis)
        assertEquals(expected = 10.0, actual = statistics.renderP50Millis)
        assertEquals(expected = 40.0, actual = statistics.renderP95Millis)
    }

    @Test
    fun `given no frames, when summarised, then every number is zero`() {
        // Arrange
        val frames = emptyList<FrameTiming>()

        // Act
        val statistics = frameStatistics(frames = frames)

        // Assert
        assertEquals(expected = 0, actual = statistics.frames)
        assertEquals(expected = 0.0, actual = statistics.totalP95Millis)
        assertEquals(expected = 0.0, actual = statistics.totalMaxMillis)
    }

    @Test
    fun `given latencies in any order, when asking the median and p95, then the sorted rank is used`() {
        // Arrange
        val latencies = listOf(90.0, 10.0, 50.0, 30.0)

        // Act
        val median = latencies.median()
        val p95 = latencies.p95()

        // Assert
        assertEquals(expected = 30.0, actual = median)
        assertEquals(expected = 90.0, actual = p95)
    }

    private fun frame(totalMillis: Long, uiMillis: Long = 0, renderMillis: Long = 0) = FrameTiming(
        totalNanos = totalMillis * NANOS_PER_MILLI,
        uiNanos = uiMillis * NANOS_PER_MILLI,
        renderNanos = renderMillis * NANOS_PER_MILLI,
    )
}
