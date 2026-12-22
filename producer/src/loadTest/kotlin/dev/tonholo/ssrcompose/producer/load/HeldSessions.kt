package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.producer.Producer
import kotlin.time.ComparableTimeMark
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.withTimeoutOrNull

private val answerLimit = 60.seconds

/**
 * The sessions a run holds open, all served in [scope], which must not fail when one of its children does.
 */
internal class HeldSessions(
    private val producer: Producer,
    private val scope: CoroutineScope,
    private val problems: Problems,
    val timeSource: TimeSource.WithComparableMarks = TimeSource.Monotonic,
    private val clientWork: ClientWork = ClientWork(),
) {
    private val held = ArrayDeque<Pair<HeldSession, Job>>()
    private var lastNumber = 0

    val count: Int get() = held.count { [_, serving] -> serving.isActive }

    val sessions: List<HeldSession> get() = held.map { it.first }

    /**
     * Opens up to [count] sessions, each after the one before has its screen. It opens no more after a problem, or
     * when [mayOpenAfter] refuses the number held, and returns how many it opened.
     */
    suspend fun openOneByOne(count: Int, screen: LoadScreen, mayOpenAfter: (Int) -> Boolean): Int {
        var opened = 0
        while (opened < count && problems.first == null && mayOpenAfter(held.size)) {
            open(screen = screen)
            opened++
        }
        return opened
    }

    /**
     * Opens up to [count] sessions, [rate] of them due each second from now, whether or not the ones before have
     * their screen. It stops for the same reasons as [openOneByOne].
     */
    suspend fun openAtRate(count: Int, rate: Int, screen: LoadScreen, mayOpenAfter: (Int) -> Boolean): Arrivals =
        arrive(count = count, screen = screen, mayOpenAfter = mayOpenAfter) { index -> 1.seconds * index / rate }

    /** Opens up to [count] sessions that are all due now. It stops for the same reasons as [openOneByOne]. */
    suspend fun openAtOnce(count: Int, screen: LoadScreen, mayOpenAfter: (Int) -> Boolean): Arrivals =
        arrive(count = count, screen = screen, mayOpenAfter = mayOpenAfter) { Duration.ZERO }

    /**
     * Counts the sessions held now, and reports the ones that are ending although nobody closed them, also when their
     * end is not over.
     */
    fun checkedCount(): Int {
        val active = count
        val ending = held.size - active
        if (ending > 0) problems.report(problem = "$ending of the sessions held was ending")
        return active
    }

    /** Closes every session and waits until they end. */
    suspend fun closeAll() {
        close(count = held.size)
    }

    /** Closes [count] of the sessions held, the last ones first, and waits until they end. */
    suspend fun close(count: Int) {
        val leaving = List(size = count) { held.removeLast() }
        leaving.forEach { [session, _] -> session.close() }
        val ended = withTimeoutOrNull(timeout = answerLimit) { leaving.map { it.second }.joinAll() }
        if (ended == null) {
            val missing = leaving.count { [_, serving] -> !serving.isCompleted }
            problems.report(problem = "$missing sessions did not end within $answerLimit")
        }
    }

    private suspend fun arrive(
        count: Int,
        screen: LoadScreen,
        mayOpenAfter: (Int) -> Boolean,
        dueAfter: (Int) -> Duration,
    ): Arrivals {
        val start = timeSource.markNow()
        val arrived = mutableListOf<Pair<HeldSession, ComparableTimeMark>>()
        val waiting = MutableStateFlow(value = 0)
        var mostWaiting = 0
        while (arrived.size < count) {
            val due = start + dueAfter(arrived.size)
            delay(duration = -due.elapsedNow())
            if (problems.first != null || !mayOpenAfter(held.size)) break
            val session = start(screen = screen)
            mostWaiting = maxOf(mostWaiting, waiting.updateAndGet { it + 1 })
            session.answered.invokeOnCompletion { waiting.update { it - 1 } }
            arrived.add(element = session to due)
        }
        val waits = waits(arrived = arrived)
        return Arrivals(opened = arrived.size, waits = waits, mostWaiting = mostWaiting)
    }

    /** The waits of the sessions that got a screen, or none when one of them did not answer in time. */
    private suspend fun waits(arrived: List<Pair<HeldSession, ComparableTimeMark>>): List<Duration> {
        val screens = withTimeoutOrNull(timeout = answerLimit) { arrived.map { it.first.answered }.awaitAll() }
        if (screens == null) {
            val missing = arrived.count { [session, _] -> !session.answered.isCompleted }
            problems.report(problem = "$missing of ${arrived.size} sessions did not answer within $answerLimit")
            return emptyList()
        }
        return screens.zip(other = arrived).mapNotNull { [screen, session] -> screen?.minus(other = session.second) }
    }

    private suspend fun open(screen: LoadScreen) {
        val session = start(screen = screen)
        val ended = withTimeoutOrNull(timeout = answerLimit) { session.answered.join() }
        if (ended == null) {
            problems.report(problem = "1 session did not answer within $answerLimit: session ${session.number}")
        }
    }

    private fun start(screen: LoadScreen): HeldSession {
        val session = HeldSession(
            number = ++lastNumber,
            screen = screen,
            problems = problems,
            timeSource = timeSource,
            clientWork = clientWork,
        )
        held.addLast(session to session.serveIn(scope = scope, producer = producer))
        return session
    }
}
