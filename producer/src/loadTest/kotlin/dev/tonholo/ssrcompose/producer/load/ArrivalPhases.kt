package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.producer.animation.percentile
import kotlin.time.Duration
import kotlin.time.DurationUnit

private const val NEW_SCREENS = 300
private const val MEDIAN = 0.5
private const val HIGH = 0.95
private const val HIGHEST = 0.99

/** The phases that time how fast screens open, with [rate] sessions arriving each second in the ramp. */
internal class ArrivalPhases(
    private val rate: Int,
    private val screen: LoadScreen,
    private val meter: PhaseMeter,
    private val report: LoadReport,
    private val problems: Problems,
) {
    /** Opens stage [number] of up to [size] sessions at the rate, and returns how many it opened. */
    suspend fun openStage(held: HeldSessions, number: Int, size: Int, mayOpenAfter: (Int) -> Boolean): Int {
        val [arrivals, cost] = meter.metered {
            held.openAtRate(count = size, rate = rate, screen = screen, mayOpenAfter = mayOpenAfter)
        }
        if (problems.first == null && arrivals.waits.isNotEmpty()) {
            val sessions = "${arrivals.opened} of $size sessions"
            report.time(
                text = "stage $number: first screen at $rate a second, $sessions, " +
                    arrivals.text(isCutShort = arrivals.opened < size),
            )
            report.time(text = "stage $number: arrivals took ${cost.text()}")
        }
        return arrivals.opened
    }

    /** Has held sessions leave and as many new ones arrive at once. */
    suspend fun newScreens(held: HeldSessions, mayOpenAfter: (Int) -> Boolean) {
        val leaving = minOf(NEW_SCREENS, held.count)
        if (problems.first != null || leaving == 0) return
        held.close(count = leaving)
        val [arrivals, cost] = meter.metered {
            held.openAtOnce(count = leaving, screen = screen, mayOpenAfter = mayOpenAfter)
        }
        if (problems.first != null) return
        if (arrivals.opened < leaving) {
            report.line(
                text = "new screens: no room for ${leaving - arrivals.opened} of $leaving sessions; " +
                    "the next lines cover ${held.count} sessions",
            )
        }
        val last = arrivals.waits.maxOrNull()
        val rateText = last?.let { "%.1f".format(arrivals.opened / it.toDouble(DurationUnit.SECONDS)) } ?: "unknown"
        val perScreen = cost.sceneThread?.takeIf { arrivals.opened > 0 }?.let { it / arrivals.opened }
        report.time(
            text = "new screens: ${arrivals.opened} of $leaving sessions arrived at once, $rateText first screens " +
                "a second, scene thread ${perScreen.microsecondsText()} for each new screen",
        )
        report.time(text = "new screens: the arrivals took ${cost.text()}")
    }

    private fun Arrivals.text(isCutShort: Boolean): String {
        val highest = waits.percentile(share = HIGHEST)
        return "p50 ${waits.percentile(share = MEDIAN).millisecondsText()}, " +
            "p95 ${waits.percentile(share = HIGH).millisecondsText()}, p99 ${highest.millisecondsText()}, " +
            "maximum ${waits.max().millisecondsText()}, most waiting at once $mostWaiting; " +
            "${verdict(percentile99 = highest, isCutShort = isCutShort)} (the server's share only)"
    }

    private fun verdict(percentile99: Duration, isCutShort: Boolean): String = if (isCutShort) {
        "no verdict on SC-005, the stage was cut short"
    } else {
        firstScreenVerdict(percentile99 = percentile99)
    }

    private fun Duration?.microsecondsText(): String = this?.let { "${it.inWholeMicroseconds} us" } ?: "unknown"
}
