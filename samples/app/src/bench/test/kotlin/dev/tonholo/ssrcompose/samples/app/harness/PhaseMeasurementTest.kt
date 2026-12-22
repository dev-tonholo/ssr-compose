package dev.tonholo.ssrcompose.samples.app.harness

import kotlin.test.Test
import kotlin.test.assertEquals

private const val KILOBYTES_PER_TWO_MEGABYTES = 2_048L
private const val KILOBYTES_PER_THREE_MEGABYTES = 3_072L
private const val KILOBYTES_PER_FOUR_MEGABYTES = 4_096L
private const val KILOBYTES_PER_FIVE_MEGABYTES = 5_120L
private const val FIRST_SCREEN_MILLIS = 250.0
private const val DROPPED_REPORTS = 4
private const val RECEIVED_FRAMES = 6L
private const val RECEIVED_BYTES = 900L
private val LATENCIES_MILLIS = listOf(10.0, 20.0, 30.0)
private const val OLD_LINE = "phase=still frames=0 droppedReports=4 over16=0 over33=0 frameP50=0.0 frameP95=0.0 " +
    "frameMax=0.0 uiP50=0.0 uiP95=0.0 renderP50=0.0 renderP95=0.0 received=6 shown=3 changeP50=20.0 " +
    "changeP95=30.0 heapEndMb=0.0 heapPeakMb=2.0 gcCount=0 gcBlocking=0 gcMillis=0 bytesReceived=900"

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
    fun `given new numbers, when written as a line, then they follow the unchanged old figures`() {
        // Arrange
        val measurement = measurement()

        // Act
        val line = measurement.toReport(phase = BenchmarkPhase.Still).toLine()

        // Assert
        val expected = "$OLD_LINE nativePeakMb=3.0 totalPssMb=4.0 firstScreenMs=250.0 rssPeakMb=5.0"
        assertEquals(expected = expected, actual = line)
    }

    private fun measurement() = PhaseMeasurement(
        frames = frameStatistics(frames = emptyList()),
        droppedReports = DROPPED_REPORTS,
        latenciesMillis = LATENCIES_MILLIS,
        received = WireTotals(frames = RECEIVED_FRAMES, bytes = RECEIVED_BYTES),
        garbage = GarbageCollections(count = 0, blockingCount = 0, millis = 0),
        heapEndKilobytes = 0L,
        heapPeakKilobytes = KILOBYTES_PER_TWO_MEGABYTES,
        nativePeakKilobytes = KILOBYTES_PER_THREE_MEGABYTES,
        totalKilobytes = KILOBYTES_PER_FOUR_MEGABYTES,
        firstScreenMillis = FIRST_SCREEN_MILLIS,
        rssPeakKilobytes = KILOBYTES_PER_FIVE_MEGABYTES,
    )
}
