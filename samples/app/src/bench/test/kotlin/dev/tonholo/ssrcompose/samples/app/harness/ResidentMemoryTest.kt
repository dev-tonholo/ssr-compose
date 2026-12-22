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
private val SMAPS = """
    Rss:                1200 kB
    Pss:                 700 kB
    Shared_Clean:        300 kB
    Rss:                  34 kB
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

    @Test
    fun `given smaps with several mappings, when parsed, then only their Rss lines are added up`() {
        // Arrange
        val lines = SMAPS.lineSequence()

        // Act
        val kilobytes = mappedResidentKilobytes(lines = lines)

        // Assert
        assertEquals(expected = 1_234L, actual = kilobytes)
    }

    @Test
    fun `given smaps with no Rss line, when parsed, then no sum is found`() {
        // Arrange
        val lines = STATUS_WITHOUT_HIGH_WATER.lineSequence()

        // Act
        val kilobytes = mappedResidentKilobytes(lines = lines)

        // Assert
        assertNull(actual = kilobytes)
    }

    @Test
    fun `given a counter below or above the exact sum, when compared, then the error is the same distance`() {
        // Arrange
        val exact = 183_456L

        // Act
        val errors = listOf(exact - 900L, exact + 900L).map { readingErrorKilobytes(counted = it, exact = exact) }

        // Assert
        assertEquals(expected = listOf(900L, 900L), actual = errors)
    }

    @Test
    fun `given a process status, when parsed, then the resident memory is read in kilobytes`() {
        // Arrange
        val status = STATUS

        // Act
        val kilobytes = residentKilobytes(status = status)

        // Assert
        assertEquals(expected = 183_456L, actual = kilobytes)
    }
}
