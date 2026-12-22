package dev.tonholo.ssrcompose.producer.animation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource.Monotonic.markNow

class DocumentLogTest {
    @Test
    fun `given documents around both ends of a window, when counted, then only those that arrived inside it count`() {
        // Arrange
        val start = markNow()
        val end = start + 100.milliseconds
        val log = DocumentLog()
        listOf(
            start - 1.milliseconds,
            start,
            start + 50.milliseconds,
            end,
            end + 1.milliseconds,
        ).forEach { log.arrived(at = it) }

        // Act
        val count = log.countBetween(start = start, end = end)

        // Assert
        assertEquals(expected = 3, actual = count)
    }

    @Test
    fun `given one document that arrived just before the end, when read after the end, then the window holds it`() {
        // Arrange
        val start = markNow()
        val end = start + 100.milliseconds
        val log = DocumentLog()
        log.arrived(at = end - 1.milliseconds)

        // Act
        val counts = listOf(
            log.countBetween(start = start, end = end),
            log.countBetween(start = end, end = end + 100.milliseconds),
        )

        // Assert
        assertEquals(expected = listOf(1, 0), actual = counts)
    }
}
