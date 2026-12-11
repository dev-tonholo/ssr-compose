package dev.tonholo.ssrcompose.samples.app.harness

import kotlin.test.Test
import kotlin.test.assertEquals

class PhaseReportTest {
    @Test
    fun `given a report, when written as a line, then every number is a key and value pair`() {
        // Arrange
        val report = PhaseReport(
            phase = "still",
            numbers = linkedMapOf("frames" to "12", "bytesReceived" to "34"),
        )

        // Act
        val line = report.toLine()

        // Assert
        assertEquals(expected = "phase=still frames=12 bytesReceived=34", actual = line)
    }

    @Test
    fun `given a line, when read back, then the report is the same`() {
        // Arrange
        val report = PhaseReport(phase = "scroll", numbers = linkedMapOf("frames" to "7"))

        // Act
        val read = PhaseReport.parse(line = report.toLine())

        // Assert
        assertEquals(expected = report, actual = read)
    }
}
