package dev.tonholo.ssrcompose.samples.app.harness

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private val STATUS = """
    Name:	sample.app
    VmPeak:	 5012340 kB
    VmHWM:	  200000 kB
    VmRSS:	  183456 kB
    VmData:	  900000 kB
    Threads:	42
""".trimIndent()
private val STATUS_WITHOUT_HIGH_WATER = """
    Name:	kthreadd
    State:	S (sleeping)
    Threads:	1
""".trimIndent()

class ResidentMemoryTest {
    @Test
    fun `given a process status, when parsed, then the high water mark is read in kilobytes`() {
        // Arrange
        val status = STATUS

        // Act
        val kilobytes = highWaterKilobytes(status = status)

        // Assert
        assertEquals(expected = 200_000L, actual = kilobytes)
    }

    @Test
    fun `given a status with no high water mark, when parsed, then none is found`() {
        // Arrange
        val status = STATUS_WITHOUT_HIGH_WATER

        // Act
        val kilobytes = highWaterKilobytes(status = status)

        // Assert
        assertNull(actual = kilobytes)
    }
}
