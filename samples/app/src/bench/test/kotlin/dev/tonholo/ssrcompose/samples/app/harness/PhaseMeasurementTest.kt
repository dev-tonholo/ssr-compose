package dev.tonholo.ssrcompose.samples.app.harness

import kotlin.test.Test
import kotlin.test.assertEquals

private const val KILOBYTES_PER_TWO_MEGABYTES = 2_048L
private const val DROPPED_REPORTS = 4
private const val RECEIVED_FRAMES = 6L
private const val RECEIVED_BYTES = 900L
private const val FIRST_SCREEN_MILLIS = 250.0
private val LATENCIES_MILLIS = listOf(10.0, 20.0, 30.0)

class PhaseMeasurementTest {
    @Test
    fun `given a measurement, when turned into a report, then it counts the ticks that have a latency`() {
        // Arrange
        val measurement = measurement()

        // Act
        val report = measurement.toReport(phase = BenchmarkPhase.Still)

        // Assert
        assertEquals(expected = LATENCIES_MILLIS.size.toString(), actual = report.numbers["shown"])
    }

    @Test
    fun `given dropped frame reports, when turned into a report, then the count is carried unchanged`() {
        // Arrange
        val measurement = measurement()

        // Act
        val report = measurement.toReport(phase = BenchmarkPhase.Scroll)

        // Assert
        assertEquals(expected = "scroll", actual = report.phase)
        assertEquals(expected = DROPPED_REPORTS.toString(), actual = report.numbers["droppedReports"])
    }

    @Test
    fun `given heap and wire numbers, when turned into a report, then they are shown in megabytes and plain counts`() {
        // Arrange
        val measurement = measurement()

        // Act
        val numbers = measurement.toReport(phase = BenchmarkPhase.Still).numbers

        // Assert
        assertEquals(expected = "2.0", actual = numbers["heapPeakMb"])
        assertEquals(expected = RECEIVED_FRAMES.toString(), actual = numbers["received"])
        assertEquals(expected = RECEIVED_BYTES.toString(), actual = numbers["bytesReceived"])
    }

    @Test
    fun `given a first screen time, when turned into a report, then it is written in milliseconds`() {
        // Arrange
        val measurement = measurement()

        // Act
        val numbers = measurement.toReport(phase = BenchmarkPhase.Still).numbers

        // Assert
        assertEquals(expected = "250.0", actual = numbers["firstScreenMs"])
    }

    @Test
    fun `given no first screen time, when turned into a report, then it is not a number`() {
        // Arrange
        val measurement = measurement().copy(firstScreenMillis = null)

        // Act
        val numbers = measurement.toReport(phase = BenchmarkPhase.Still).numbers

        // Assert
        assertEquals(expected = "n/a", actual = numbers["firstScreenMs"])
    }

    private fun measurement() = PhaseMeasurement(
        frames = frameStatistics(frames = emptyList()),
        droppedReports = DROPPED_REPORTS,
        latenciesMillis = LATENCIES_MILLIS,
        received = WireTotals(frames = RECEIVED_FRAMES, bytes = RECEIVED_BYTES),
        garbage = GarbageCollections(count = 0, blockingCount = 0, millis = 0),
        heapEndKilobytes = 0L,
        heapPeakKilobytes = KILOBYTES_PER_TWO_MEGABYTES,
        firstScreenMillis = FIRST_SCREEN_MILLIS,
    )
}
