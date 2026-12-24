package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.producer.Producer
import java.lang.management.ManagementFactory
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope

private const val PASSED = 0
private const val FAILED = 1

/** One run of the load test: sessions opened in stages, with the memory read after each. */
internal class LoadRun(
    private val settings: LoadSettings,
    private val producer: Producer,
    private val print: (String) -> Unit,
    private val stages: MemoryStages = MemoryStages(),
    private val timeSource: TimeSource.WithComparableMarks = TimeSource.Monotonic,
) {
    private val problems = Problems()

    /** Returns the exit status: 0 when every session was held with no problem, and 1 when not. */
    suspend fun run(): Int = supervisorScope {
        launch(start = CoroutineStart.UNDISPATCHED) {
            producer.events.collect { problems.report(problem = "the producer reported $it") }
        }
        val sessions = HeldSessions(
            producer = producer,
            scope = this,
            screen = settings.screen,
            problems = problems,
            timeSource = timeSource,
        )
        stages.readBase()
        openInStages(sessions = sessions)
        settings.rate?.let { openArrivals(sessions = sessions, rate = it) }
        val status = conclude(sessions = sessions)
        sessions.closeClients()
        coroutineContext.cancelChildren()
        status
    }

    private suspend fun openInStages(sessions: HeldSessions) {
        while (sessions.openedCount < settings.sessions && problems.first == null) {
            sessions.open(count = minOf(settings.stage, settings.sessions - sessions.openedCount))
            if (problems.first == null) reportStage(opened = sessions.openedCount)
        }
    }

    private suspend fun openArrivals(sessions: HeldSessions, rate: Int) {
        if (problems.first != null) return
        sessions.openAtRate(count = settings.arrivalCount, rate = rate)?.let { line(text = it.summary()) }
    }

    private fun reportStage(opened: Int) {
        val memory = stages.readStage(sessions = opened)
        line(text = "$opened sessions: $memory; per session ${stages.slope()}")
    }

    private fun conclude(sessions: HeldSessions): Int {
        val held = sessions.activeCount
        val problem = problems.first
        val loadAverage = ManagementFactory.getOperatingSystemMXBean().systemLoadAverage
        val asked = settings.sessions + settings.arrivalCount
        line(text = "held $held of $asked sessions")
        if (problem != null) line(text = "PROBLEM: $problem")
        line(text = "load average $loadAverage")
        return if (held == asked && problem == null) PASSED else FAILED
    }

    private fun line(text: String) {
        print("LOAD $text")
    }
}
