package dev.tonholo.ssrcompose.producer.load

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class FirstScreenVerdictTest {
    @Test
    fun `given a 99th percentile of one second, when judged, then SC-005 cannot hold at this rate`() {
        // Arrange
        val percentile = 1.seconds

        // Act
        val verdict = firstScreenVerdict(percentile99 = percentile)

        // Assert
        assertEquals(expected = "SC-005 cannot hold at this rate", actual = verdict)
    }

    @Test
    fun `given a 99th percentile under one second, when judged, then SC-005 is only not ruled out`() {
        // Arrange
        val percentile = 999.milliseconds

        // Act
        val verdict = firstScreenVerdict(percentile99 = percentile)

        // Assert
        assertEquals(expected = "SC-005 not ruled out", actual = verdict)
    }
}
