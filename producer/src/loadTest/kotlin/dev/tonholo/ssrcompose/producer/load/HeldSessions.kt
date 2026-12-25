package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.producer.Producer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.ComparableTimeMark
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

private val answerLimit = 60.seconds

/** The sessions a run holds open, all served in [scope], which must not fail when one of its children does. */
internal class HeldSessions(
    private val producer: Producer,
    private val scope: CoroutineScope,
    private val screen: LoadScreen,
    private val problems: Problems,
    private val timeSource: TimeSource.WithComparableMarks,
    private val answer: UpdateAnswer? = null,
) {
    private val held = mutableListOf<Pair<HeldSession, Job>>()

    val openedCount: Int get() = held.size

    val activeCount: Int get() = held.count { [_, serving] -> serving.isActive }

    /** Opens [count] sessions, each after the one before has its screen, and no more after a problem. */
    suspend fun open(count: Int) {
        repeat(times = count) {
            if (problems.first != null) return
            openNext()
        }
    }

    /**
     * Opens [count] sessions, [rate] of them planned each second, whether or not the ones before have their screen.
     * Returns null after a problem, and then it opens no more.
     */
    suspend fun openAtRate(count: Int, rate: Int): Arrivals? {
        val start = timeSource.markNow()
        val arriving = mutableListOf<Pair<HeldSession, ComparableTimeMark>>()
        while (arriving.size < count && problems.first == null) {
            val planned = start + 1.seconds * arriving.size / rate
            delay(duration = -planned.elapsedNow())
            arriving.add(element = start() to planned)
        }
        awaitScreens(sessions = arriving.map { it.first })
        if (problems.first != null) return null
        val arrived = arriving.mapNotNull { [session, planned] -> session.answered.await()?.let { it to planned } }
        return Arrivals(
            rate = rate,
            waits = arrived.map { [screen, planned] -> screen - planned },
            span = arrived.maxOf { [screen, _] -> screen - start },
        )
    }

    /**
     * Writes with [write], which returns the new count, and waits until every session has a frame with it. Returns
     * the wait of each one from the write to that frame, or null after a problem.
     */
    suspend fun timeWrite(write: () -> Int): List<Duration>? {
        val sessions = held.map { it.first }
        val start = timeSource.markNow()
        val count = write()
        awaitEach(sessions = sessions, wanted = "new count", isThere = { it.hasCount(count = count) }) {
            it.awaitCount(count = count)
        }
        if (problems.first != null) return null
        return sessions.mapNotNull { session -> session.awaitCount(count = count)?.let { it - start } }
    }

    /** Writes with [write] once and waits until every session matches the wanted update state for [answer]. */
    suspend fun bringToState(answer: UpdateAnswer, write: () -> Int) {
        val sessions = held.map { it.first }
        val targets = sessions.associateWith { session ->
            when (answer) {
                UpdateAnswer.Waiting -> 1
                UpdateAnswer.Shown, UpdateAnswer.Declined -> session.updateCount() + 1
            }
        }
        write()
        awaitEach(
            sessions = sessions,
            wanted = "update",
            isThere = { it.updateCount() >= targets.getValue(it) },
        ) { it.awaitUpdates(target = targets.getValue(it)) }
    }

    fun closeClients() {
        held.forEach { [session, _] -> session.client.close() }
    }

    private suspend fun openNext() {
        awaitScreens(sessions = listOf(start()))
    }

    private fun start(): HeldSession {
        val session = HeldSession(
            number = held.size + 1,
            screen = screen,
            problems = problems,
            timeSource = timeSource,
            answer = answer,
        )
        held.add(element = session to session.serveIn(scope = scope, producer = producer))
        return session
    }

    private suspend fun awaitScreens(sessions: List<HeldSession>) {
        awaitEach(sessions = sessions, wanted = "screen", isThere = { it.answered.isCompleted }) { it.answered.join() }
    }

    private suspend fun awaitEach(
        sessions: List<HeldSession>,
        wanted: String,
        isThere: (HeldSession) -> Boolean,
        await: suspend (HeldSession) -> Unit,
    ) {
        if (withTimeoutOrNull(timeout = answerLimit) { sessions.forEach { await(it) } } != null) return
        val missing = sessions.firstOrNull { !isThere(it) } ?: return
        problems.report(problem = "session ${missing.number} got no $wanted within $answerLimit")
    }
}
