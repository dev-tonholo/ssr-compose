package dev.tonholo.ssrcompose.samples.app.harness

import dev.tonholo.ssrcompose.samples.app.harness.BenchmarkPhase.Done
import dev.tonholo.ssrcompose.samples.app.harness.BenchmarkPhase.Scroll
import dev.tonholo.ssrcompose.samples.app.harness.BenchmarkPhase.Still
import dev.tonholo.ssrcompose.samples.app.harness.BenchmarkPhase.Warming
import java.io.File
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay

private const val WARMUP_SECONDS = 5
private const val POLL_MILLIS = 200L
private val MemorySampleInterval = 500.milliseconds
private val PauseBetweenPhases = 3.seconds

internal enum class BenchmarkPhase(val key: String) {
    Warming(key = "warming"),
    Still(key = "still"),
    Scroll(key = "scroll"),
    Done(key = "done"),
    ;

    val endedKey: String get() = "$key-ended"
}

/** What a run needs from the app. [clockSamples] pings the server clock. */
internal class BenchmarkTools(
    val frames: FrameRecorder,
    val ticks: TickLatencies,
    val firstScreen: FirstScreenTimer,
    val wire: WireCounters,
    val clockSamples: suspend () -> List<ClockSample>,
)

/**
 * Runs the still phase and then the scroll phase of one case and writes what it measured to files in [directory].
 * The script reads `<label>.status` to know the phase and `<label>.result` for one line per finished phase. It looks
 * once a second, so the pause between the phases lets it see `still-ended`.
 */
internal class BenchmarkRun(
    private val plan: BenchmarkPlan,
    private val tools: BenchmarkTools,
    private val directory: File,
) {
    suspend fun run() {
        writeStatus(status = Warming.key)
        while (!tools.ticks.hasDrawn) delay(POLL_MILLIS)
        delay(WARMUP_SECONDS.seconds)
        val offset = estimateClockOffset(samples = tools.clockSamples())
        report(phase = Still, seconds = plan.stillSeconds, offset = offset)
        delay(duration = PauseBetweenPhases)
        report(phase = Scroll, seconds = plan.scrollSeconds, offset = offset)
        writeStatus(status = Done.key)
    }

    private suspend fun report(phase: BenchmarkPhase, seconds: Int, offset: ClockOffset) {
        val measurement = measure(phase = phase, seconds = seconds, offset = offset)
        File(directory, "${plan.label}.result").appendText(measurement.toReport(phase = phase).toLine() + "\n")
    }

    private suspend fun measure(phase: BenchmarkPhase, seconds: Int, offset: ClockOffset): PhaseMeasurement {
        tools.frames.clear()
        tools.ticks.reset()
        val wireBefore = tools.wire.received()
        val garbageBefore = GarbageCollections.now()
        writeStatus(status = phase.key)
        val highWaterStart = processHighWaterKilobytes()
        val peaks = peakMemory(interval = MemorySampleInterval, readers = MemoryReaders()) { delay(seconds.seconds) }
        writeStatus(status = phase.endedKey)
        val highWater = processHighWaterKilobytes()
        return PhaseMeasurement(
            frames = tools.frames.figures(),
            droppedReports = tools.frames.droppedReports(),
            ticks = tools.ticks.figures(offset = offset),
            received = tools.wire.received() - wireBefore,
            garbage = GarbageCollections.now() - garbageBefore,
            heapEndKilobytes = usedHeapKilobytes(),
            heapPeakKilobytes = peaks.heapKilobytes,
            nativePeakKilobytes = peaks.nativeKilobytes,
            totalKilobytes = processTotalKilobytes(),
            rssHighWaterStartKilobytes = highWaterStart,
            rssHighWaterKilobytes = highWater,
            firstScreenMillis = tools.firstScreen.millis(),
            rssReadGapKilobytes = processReadGapKilobytes(),
        )
    }

    private fun writeStatus(status: String) {
        File(directory, "${plan.label}.status").writeText(status)
    }
}
