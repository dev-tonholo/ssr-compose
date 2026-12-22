package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.producer.Producer
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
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
) {
    private val held = ArrayDeque<Pair<HeldSession, Job>>()
    private var lastNumber = 0

    val count: Int get() = held.count { [_, serving] -> serving.isActive }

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
        val leaving = held.toList()
        held.clear()
        leaving.forEach { [session, _] -> session.close() }
        val ended = withTimeoutOrNull(timeout = answerLimit) { leaving.map { it.second }.joinAll() }
        if (ended == null) {
            val missing = leaving.count { [_, serving] -> !serving.isCompleted }
            problems.report(problem = "$missing sessions did not end within $answerLimit")
        }
    }

    private suspend fun open(screen: LoadScreen) {
        val session = HeldSession(number = ++lastNumber, screen = screen, problems = problems)
        held.addLast(session to session.serveIn(scope = scope, producer = producer))
        val answer = withTimeoutOrNull(timeout = answerLimit) { session.answered.await() }
        if (answer == null) {
            problems.report(problem = "1 session did not answer within $answerLimit: session ${session.number}")
        }
    }
}
