package dev.tonholo.ssrcompose.samples.app.harness

import java.util.Locale

private const val KILOBYTES_PER_MEGABYTE = 1024.0
private const val ONE_DECIMAL = "%.1f"

/** What one phase measured, before it is turned into the numbers the script reads. */
internal data class PhaseMeasurement(
    val frames: FrameStatistics,
    val droppedReports: Int,
    val latenciesMillis: List<Double>,
    val received: WireTotals,
    val garbage: GarbageCollections,
    val heapEndKilobytes: Long,
    val heapPeakKilobytes: Long,
    val nativePeakKilobytes: Long,
    val totalKilobytes: Long,
    val firstScreenMillis: Double,
    val rssPeakKilobytes: Long,
) {
    fun toReport(phase: BenchmarkPhase) = PhaseReport(
        phase = phase.key,
        numbers = linkedMapOf(
            "frames" to frames.frames.toString(),
            "droppedReports" to droppedReports.toString(),
            "over16" to frames.overOneFrame.toString(),
            "over33" to frames.overTwoFrames.toString(),
            "frameP50" to frames.totalP50Millis.oneDecimal(),
            "frameP95" to frames.totalP95Millis.oneDecimal(),
            "frameMax" to frames.totalMaxMillis.oneDecimal(),
            "uiP50" to frames.uiP50Millis.oneDecimal(),
            "uiP95" to frames.uiP95Millis.oneDecimal(),
            "renderP50" to frames.renderP50Millis.oneDecimal(),
            "renderP95" to frames.renderP95Millis.oneDecimal(),
            "received" to received.frames.toString(),
            "shown" to latenciesMillis.size.toString(),
            "changeP50" to latenciesMillis.median().oneDecimal(),
            "changeP95" to latenciesMillis.p95().oneDecimal(),
            "heapEndMb" to (heapEndKilobytes / KILOBYTES_PER_MEGABYTE).oneDecimal(),
            "heapPeakMb" to (heapPeakKilobytes / KILOBYTES_PER_MEGABYTE).oneDecimal(),
            "gcCount" to garbage.count.toString(),
            "gcBlocking" to garbage.blockingCount.toString(),
            "gcMillis" to garbage.millis.toString(),
            "bytesReceived" to received.bytes.toString(),
            "nativePeakMb" to (nativePeakKilobytes / KILOBYTES_PER_MEGABYTE).oneDecimal(),
            "totalPssMb" to (totalKilobytes / KILOBYTES_PER_MEGABYTE).oneDecimal(),
            "firstScreenMs" to firstScreenMillis.oneDecimal(),
            "rssPeakMb" to (rssPeakKilobytes / KILOBYTES_PER_MEGABYTE).oneDecimal(),
        ),
    )

    private fun Double.oneDecimal() = String.format(Locale.ROOT, ONE_DECIMAL, this)
}
