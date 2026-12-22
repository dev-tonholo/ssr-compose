package dev.tonholo.ssrcompose.samples.app.harness

import kotlin.io.path.createTempFile
import kotlin.io.path.deleteIfExists
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals

private val STATUS = """
    Name:	sample.app
    VmPeak:	 5012340 kB
    VmHWM:	  200000 kB
    VmRSS:	  183456 kB
    VmData:	  900000 kB
    Threads:	42
""".trimIndent()
private val STATUS_WITHOUT_RESIDENT = """
    Name:	kthreadd
    State:	S (sleeping)
    Threads:	1
""".trimIndent()

class ResidentMemoryTest {
    @Test
    fun `given a process status, when parsed, then the resident size is read in kilobytes`() {
        // Arrange
        val status = STATUS

        // Act
        val kilobytes = residentKilobytes(status = status)

        // Assert
        assertEquals(expected = 183_456L, actual = kilobytes)
    }

    @Test
    fun `given a status with no resident size, when parsed, then none is found`() {
        // Arrange
        val status = STATUS_WITHOUT_RESIDENT

        // Act
        val kilobytes = residentKilobytes(status = status)

        // Assert
        assertEquals(expected = NO_RESIDENT_SIZE, actual = kilobytes)
    }

    @Test
    fun `given a status file that changes, when read again, then the new size is read`() {
        // Arrange
        val file = createTempFile()
        file.writeText(STATUS)

        try {
            ResidentMemoryReader(file = file.toFile()).use { reader ->
                val first = reader.kilobytes()
                file.writeText("VmRSS:\t 900 kB\n")

                // Act
                val second = reader.kilobytes()

                // Assert
                assertEquals(expected = 183_456L, actual = first)
                assertEquals(expected = 900L, actual = second)
            }
        } finally {
            file.deleteIfExists()
        }
    }
}
