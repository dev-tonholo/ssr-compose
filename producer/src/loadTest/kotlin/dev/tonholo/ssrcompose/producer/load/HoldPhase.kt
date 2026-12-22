package dev.tonholo.ssrcompose.producer.load

import kotlin.time.Duration
import kotlinx.coroutines.delay

/** Holds the sessions with nothing to do, and fails the run when a frame is sent meanwhile. */
internal class HoldPhase(
    private val clientWork: ClientWork,
    private val meter: PhaseMeter,
    private val report: LoadReport,
    private val problems: Problems,
) {
    suspend fun hold(held: Int, duration: Duration) {
        if (problems.first != null) return
        if (duration == Duration.ZERO) {
            report.line(text = "hold: skipped, nothing was watched")
            return
        }
        val before = clientWork.frames
        report.line(text = "hold: $held sessions for $duration with nothing to do")
        val cost = meter.metered { delay(duration = duration) }.cost
        val frames = clientWork.frames - before
        report.time(text = "hold: $frames frames sent; ${cost.text()}")
        if (frames > 0) problems.report(problem = "$frames frames were sent during the hold")
    }
}
