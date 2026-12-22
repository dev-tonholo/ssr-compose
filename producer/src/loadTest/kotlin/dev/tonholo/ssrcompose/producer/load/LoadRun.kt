package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.producer.Producer
import kotlin.time.measureTimedValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope

private const val WARM_UP_SESSIONS = 20
private const val FIRST_STAGE_SESSIONS = 100
private const val KB_PER_MB = 1024L
private const val PASSED = 0
private const val FAILED = 1

/**
 * One run: a warm up, then sessions opened in stages with the memory read after each, and then timed phases. A host
 * that has no room during the warm up ends the run with no session held, no reading and no timed phase.
 */
internal class LoadRun(
    private val settings: LoadSettings,
    private val producer: Producer,
    private val countUp: () -> Unit,
    private val stages: MemoryStages,
    private val host: Host,
    private val report: LoadReport,
) {
    private val problems = Problems()
    private var availableAtBaseKb: Long? = null
    private val swap = SwapReadings(readKb = host::swappedKb)
    private val clientWork = ClientWork()
    private val meter = PhaseMeter(clientWork = clientWork, loadAverage = host::loadAverage)
    private val holding = HoldPhase(clientWork = clientWork, meter = meter, report = report, problems = problems)
    private val writing = StateWritePhase(
        screen = settings.screen,
        countUp = countUp,
        meter = meter,
        report = report,
        problems = problems,
    )
    private val arrivals = settings.rate?.let { rate ->
        ArrivalPhases(
            rate = rate,
            screen = settings.screen,
            meter = meter,
            report = report,
            problems = problems,
        )
    }

    /** Returns the exit status: 0 when every check passed and 1 when one failed. */
    suspend fun run(): Int = supervisorScope {
        launch(start = CoroutineStart.UNDISPATCHED) {
            producer.events.collect { problems.report(problem = "the producer reported $it") }
        }
        val loadAtStart = host.loadAverage()
        report.startedAt(loadAverage = loadAtStart)
        report.environment(availableKb = host.availableKb(), swappedKb = swap.read(), loadAverage = loadAtStart)
        val held = HeldSessions(producer = producer, scope = this, problems = problems, clientWork = clientWork)
        val warmUpStop = warmUp(held = held)
        val stopped = warmUpStop ?: ramp(held = held)
        val reached = held.checkedCount()
        if (warmUpStop == null) timedPhases(held = held)
        val status = conclude(held = held, reached = reached, stopped = stopped)
        report.notChecked(timedScreens = arrivals != null && warmUpStop == null)
        coroutineContext.cancelChildren()
        status
    }

    private suspend fun timedPhases(held: HeldSessions) {
        holding.hold(held = held.count, duration = settings.hold)
        arrivals?.newScreens(held = held, mayOpenAfter = host::mayOpenAfter)
        writing.run(held = held)
    }

    /** Returns why the run stops before its ramp, or null when it goes on. The base is read only when it does. */
    private suspend fun warmUp(held: HeldSessions): StopReason? {
        val opened = held.openOneByOne(
            count = WARM_UP_SESSIONS,
            screen = settings.screen,
            mayOpenAfter = host::mayOpenAfter,
        )
        held.closeAll()
        if (opened < WARM_UP_SESSIONS && problems.first == null) return StopReason.MachineMemory
        availableAtBaseKb = host.availableKb()
        report.base(memory = stages.readBase(), availableKb = availableAtBaseKb)
        return null
    }

    /** Returns why the ramp stopped short, or null when it did not. */
    private suspend fun CoroutineScope.ramp(held: HeldSessions): StopReason? {
        val rule = StopRule(
            stages = stages,
            heapMaxKb = host.heapMaxKb,
            hasRoom = { host.mayOpenAfter(held.count) },
            swap = swap,
        )
        var stopped: StopReason? = null
        while (stopped == null && held.count < settings.sessions && problems.first == null) {
            val next = minOf(stageLimit(), settings.sessions - held.count)
            stopped = rule.stopBefore(nextStage = next) ?: openStage(held = held, size = next)
        }
        return stopped
    }

    /** The first stage stays small, because the heap that one session needs is not known before it. */
    private fun stageLimit(): Int =
        if (stages.count == 0) minOf(settings.stage, FIRST_STAGE_SESSIONS) else settings.stage

    /** Returns why the stage opened fewer sessions than [size], when no problem did that. */
    private suspend fun openStage(held: HeldSessions, size: Int): StopReason? {
        val opened = arrivals?.openStage(
            held = held,
            number = stages.count + 1,
            size = size,
            mayOpenAfter = host::mayOpenAfter,
        ) ?: held.openOneByOne(count = size, screen = settings.screen, mayOpenAfter = host::mayOpenAfter)
        val active = held.checkedCount()
        if (problems.first != null) return null
        if (opened > 0) readStage(sessions = active)
        return StopReason.MachineMemory.takeIf { opened < size }
    }

    private fun readStage(sessions: Int) {
        val residentBeforeKb = host.residentKb()
        [val memory, val took] = measureTimedValue { stages.readStage(sessions = sessions) }
        val reserveMb = settings.guard.floorMb + settings.guard.marginMb
        val reading = StageReading(
            number = stages.count,
            sessions = sessions,
            residentBeforeKb = residentBeforeKb,
            memory = memory,
            took = took,
            swappedKb = swap.read(),
            availableKb = host.availableKb(),
            slope = stages.slope(),
            inUsePerSessionKb = stages.inUsePerSessionKb(),
            projection = availableAtBaseKb?.let {
                stages.projection(hostAvailableKb = it, reserveKb = reserveMb * KB_PER_MB)
            },
        )
        report.stage(reading = reading)
        reading.projection?.let { report.projection(number = reading.number, projection = it, reserveMb = reserveMb) }
    }

    private fun conclude(held: HeldSessions, reached: Int, stopped: StopReason?): Int {
        val availableKb = host.availableKb()
        val swappedKb = swap.read()
        val loadAverage = host.loadAverage()
        held.checkedCount()
        val why = stopped?.let { "the ramp stopped for ${it.label}" } ?: "the ramp did not stop early"
        report.line(
            text = "held $reached of ${settings.sessions} sessions with the ${settings.screen.label} screen; $why",
        )
        report.environment(availableKb = availableKb, swappedKb = swappedKb, loadAverage = loadAverage)
        val problem = problems.first
        if (problem != null) {
            report.line(text = "PROBLEM: $problem")
            return FAILED
        }
        val verdict = sessionsVerdict(
            asked = settings.sessions,
            held = reached,
            swap = swap.worst,
            screen = settings.screen,
        )
        report.line(text = verdict.text)
        return if (verdict.failed) FAILED else PASSED
    }
}
