package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.producer.animation.percentile
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.withTimeoutOrNull

private const val WRITES = 3
private const val MEDIAN = 0.5
private const val HIGH = 0.95
private const val NAMED_SESSIONS = 20
private val baseLimit = 30.seconds
private val limitForEachSession = 20.milliseconds

private fun writeLimit(sessions: Int): Duration = baseLimit + limitForEachSession * sessions

/** What one write reached: the wait of each session that got it, and the numbers of the ones that did not. */
internal data class WriteRound(val waits: List<Duration>, val missing: List<Int>)

/** Writes the state that every rows screen reads, and times how long it takes to reach each session. */
internal class StateWritePhase(
    private val screen: LoadScreen,
    private val countUp: () -> Unit,
    private val meter: PhaseMeter,
    private val report: LoadReport,
    private val problems: Problems,
    private val limit: (sessions: Int) -> Duration = ::writeLimit,
) {
    /** Writes three times, and stops at the first problem. */
    suspend fun run(held: HeldSessions) {
        if (problems.first != null) return
        if (screen == LoadScreen.Empty) {
            report.line(text = "state write skipped: the ${screen.label} screen has no counter")
            return
        }
        var number = 1
        while (number <= WRITES && problems.first == null) {
            writeOnce(held = held, number = number++)
        }
    }

    suspend fun writeOnce(held: HeldSessions, number: Int): WriteRound {
        val sessions = held.sessions
        val roundLimit = limit(sessions.size)
        val [round, cost] = meter.metered { write(held = held, sessions = sessions, roundLimit = roundLimit) }
        val perSession = cost.sceneThread?.takeIf { round.waits.isNotEmpty() }?.let { it / round.waits.size }
        report.time(text = "write $number: ${round.text(held = sessions.size)}")
        report.time(
            text = "write $number: scene thread ${perSession?.inWholeMicroseconds ?: "unknown"} us for each " +
                "session; ${cost.text()}",
        )
        if (round.missing.isNotEmpty()) {
            problems.report(
                problem = "${round.missing.size} of ${sessions.size} sessions did not get the new value within " +
                    "$roundLimit: ${round.missing.named()}",
            )
        }
        return round
    }

    private suspend fun write(held: HeldSessions, sessions: List<HeldSession>, roundLimit: Duration): WriteRound {
        val answers = sessions.map { it.number to it.nextCount() }
        val start = held.timeSource.markNow()
        countUp()
        withTimeoutOrNull(timeout = roundLimit) { answers.map { it.second }.joinAll() }
        val waits = mutableListOf<Duration>()
        val missing = mutableListOf<Int>()
        answers.forEach { [session, answer] ->
            val arrived = if (answer.isCompleted) answer.await() else null
            if (arrived == null) missing.add(element = session) else waits.add(element = arrived - start)
        }
        return WriteRound(waits = waits, missing = missing)
    }

    private fun WriteRound.text(held: Int): String {
        val reached = "${waits.size} of $held sessions got the new value"
        val last = waits.maxOrNull() ?: return reached
        val perSecond = "%.1f".format(waits.size / last.toDouble(DurationUnit.SECONDS))
        return "$reached; first ${waits.min().millisecondsText()}, " +
            "median ${waits.percentile(share = MEDIAN).millisecondsText()}, " +
            "p95 ${waits.percentile(share = HIGH).millisecondsText()}, last ${last.millisecondsText()}; " +
            "$perSecond sessions a second"
    }

    private fun List<Int>.named(): String {
        val names = take(n = NAMED_SESSIONS).joinToString { "session $it" }
        val others = size - NAMED_SESSIONS
        return if (others > 0) "$names and $others more" else names
    }
}
