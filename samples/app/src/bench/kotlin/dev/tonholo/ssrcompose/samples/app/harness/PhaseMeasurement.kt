package dev.tonholo.ssrcompose.samples.app.harness

import java.util.Locale

private const val KILOBYTES_PER_MEGABYTE = 1024.0
private const val ONE_DECIMAL = "%.1f"
private const val NOT_MEASURED = "n/a"

/** What one phase measured, before it is turned into the numbers the script reads. */
internal data class PhaseMeasurement(
    val frames: FrameFigures,
    val droppedReports: Int,
    val ticks: TickFigures,
    val received: WireTotals,
    val garbage: GarbageCollections,
    val heapEndKilobytes: Long,
    val heapPeakKilobytes: Long,
    val nativePeakKilobytes: Long,
    val totalKilobytes: Long,
    val firstScreenMillis: Double?,
    val rssHighWaterStartKilobytes: Long,
    val rssHighWaterKilobytes: Long,
    val rssReadGapKilobytes: Long,
) {
    fun toReport(phase: BenchmarkPhase) = PhaseReport(
        phase = phase.key,
        numbers = linkedMapOf(
            "frames" to frames.count.toString(),
            "droppedReports" to droppedReports.toString(),
            "over16" to frameFigure { overOneFrame.toString() },
            "over33" to frameFigure { overTwoFrames.toString() },
            "frameP50" to frameFigure { totalP50Millis.oneDecimal() },
            "frameP95" to frameFigure { totalP95Millis.oneDecimal() },
            "frameMax" to frameFigure { totalMaxMillis.oneDecimal() },
            "uiP50" to frameFigure { uiP50Millis.oneDecimal() },
            "uiP95" to frameFigure { uiP95Millis.oneDecimal() },
            "renderP50" to frameFigure { renderP50Millis.oneDecimal() },
            "renderP95" to frameFigure { renderP95Millis.oneDecimal() },
            "received" to received.frames.toString(),
            "shown" to ticks.shown.toString(),
            "changeP50" to latencyFigure { median() },
            "changeP95" to latencyFigure { p95() },
            "heapEndMb" to (heapEndKilobytes / KILOBYTES_PER_MEGABYTE).oneDecimal(),
            "heapPeakMb" to (heapPeakKilobytes / KILOBYTES_PER_MEGABYTE).oneDecimal(),
            "gcCount" to garbage.count.toString(),
            "gcBlocking" to garbage.blockingCount.toString(),
            "gcMillis" to garbage.millis.toString(),
            "bytesReceived" to received.bytes.toString(),
            "nativePeakMb" to (nativePeakKilobytes / KILOBYTES_PER_MEGABYTE).oneDecimal(),
            "totalPssMb" to (totalKilobytes / KILOBYTES_PER_MEGABYTE).oneDecimal(),
            "firstScreenMs" to (firstScreenMillis?.oneDecimal() ?: NOT_MEASURED),
            "rssHighWaterStartMb" to (rssHighWaterStartKilobytes / KILOBYTES_PER_MEGABYTE).oneDecimal(),
            "rssHighWaterMb" to (rssHighWaterKilobytes / KILOBYTES_PER_MEGABYTE).oneDecimal(),
            "rssHighWaterStartKiB" to rssHighWaterStartKilobytes.toString(),
            "rssHighWaterKiB" to rssHighWaterKilobytes.toString(),
            "rssReadGapKiB" to rssReadGapKilobytes.toString(),
            "longestGapMs" to (ticks.longestGapMillis?.oneDecimal() ?: NOT_MEASURED),
        ),
    )

    private fun frameFigure(figure: FrameStatistics.() -> String) = frames.statistics?.figure() ?: NOT_MEASURED

    private fun latencyFigure(figure: List<Double>.() -> Double) =
        ticks.latenciesMillis?.figure()?.oneDecimal() ?: NOT_MEASURED

    private fun Double.oneDecimal() = String.format(Locale.ROOT, ONE_DECIMAL, this)
}
