package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.producer.Producer
import dev.tonholo.ssrcompose.producer.ProducerEvent
import java.lang.management.ManagementFactory
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope

private const val PASSED = 0
private const val FAILED = 1
private const val WARM_UP_WRITES = 5
private const val MEASURED_WRITES = 20
private val answerSettleDelay = 500.milliseconds

/**
 * One run of the load test: sessions opened in stages, with the memory read after each, then sessions that arrive at
 * the rate of [settings], if it has one, and a state write that every screen shows, if the screen has state.
 */
internal class LoadRun(
    private val settings: LoadSettings,
    private val producer: Producer,
    private val print: (String) -> Unit,
    private val stages: MemoryStages = MemoryStages(),
    private val timeSource: TimeSource.WithComparableMarks = TimeSource.Monotonic,
    private val write: () -> Int,
) {
    private val problems = Problems()

    /**
     * Returns the exit status: 0 when every session was held with no problem, and 1 when not. A held scene thread is
     * printed and is no problem.
     */
    suspend fun run(): Int = supervisorScope {
        launch(start = CoroutineStart.UNDISPATCHED) {
            producer.events.collect { event ->
                val text = "the producer reported $event"
                when (event) {
                    is ProducerEvent.SceneThreadHeld -> line(text = "NOTE: $text")
                    else -> problems.report(problem = text)
                }
            }
        }
        val sessions = HeldSessions(
            producer = producer,
            scope = this,
            screen = settings.screen,
            problems = problems,
            timeSource = timeSource,
            answer = settings.answer,
        )
        stages.readBase()
        openInStages(sessions = sessions)
        if (settings.answer == null) {
            settings.rate?.let { openArrivals(sessions = sessions, rate = it) }
            writeState(sessions = sessions)
        }
        val status = conclude(sessions = sessions)
        sessions.closeClients()
        coroutineContext.cancelChildren()
        status
    }

    private suspend fun openInStages(sessions: HeldSessions) {
        while (sessions.openedCount < settings.sessions && problems.first == null) {
            sessions.open(count = minOf(settings.stage, settings.sessions - sessions.openedCount))
            val answer = settings.answer
            if (answer != null && problems.first == null) {
                sessions.bringToState(answer = answer, write = write)
                if (answer != UpdateAnswer.Waiting) delay(duration = answerSettleDelay)
            }
            if (problems.first == null) reportStage(opened = sessions.openedCount)
        }
    }

    private suspend fun openArrivals(sessions: HeldSessions, rate: Int) {
        if (problems.first != null) return
        sessions.openAtRate(count = settings.arrivalCount, rate = rate)?.let { line(text = it.summary()) }
    }

    private suspend fun writeState(sessions: HeldSessions) {
        if (settings.screen == LoadScreen.Empty) {
            line(text = "state write skipped: the ${settings.screen.label} screen has no counter")
            return
        }
        val writes = mutableListOf<List<Duration>>()
        while (writes.size < WARM_UP_WRITES + MEASURED_WRITES && problems.first == null) {
            sessions.timeWrite(write = write)?.let { writes.add(element = it) }
        }
        if (problems.first != null) return
        line(text = StateWriteCost(writes = writes.drop(n = WARM_UP_WRITES)).summary())
    }

    private fun reportStage(opened: Int) {
        val memory = stages.readStage(sessions = opened)
        line(text = "$opened sessions: $memory; per session ${stages.slope()}")
    }

    private fun conclude(sessions: HeldSessions): Int {
        val held = sessions.activeCount
        val problem = problems.first
        val loadAverage = ManagementFactory.getOperatingSystemMXBean().systemLoadAverage
        val asked = settings.sessions + if (settings.answer == null) settings.arrivalCount else 0
        line(text = "held $held of $asked sessions")
        if (problem != null) line(text = "PROBLEM: $problem")
        line(text = "load average $loadAverage")
        return if (held == asked && problem == null) PASSED else FAILED
    }

    private fun line(text: String) {
        print("LOAD $text")
    }
}
