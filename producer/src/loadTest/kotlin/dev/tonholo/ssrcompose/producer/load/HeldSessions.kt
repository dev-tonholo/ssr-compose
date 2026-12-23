package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.producer.Producer
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.withTimeoutOrNull

private val answerLimit = 60.seconds

/** The sessions a run holds open, all served in [scope], which must not fail when one of its children does. */
internal class HeldSessions(
    private val producer: Producer,
    private val scope: CoroutineScope,
    private val screen: LoadScreen,
    private val problems: Problems,
) {
    private val held = mutableListOf<Pair<LoadClient, Job>>()

    val openedCount: Int get() = held.size

    val activeCount: Int get() = held.count { [_, serving] -> serving.isActive }

    /** Opens [count] sessions, each after the one before has its screen, and no more after a problem. */
    suspend fun open(count: Int) {
        repeat(times = count) {
            if (problems.first != null) return
            openNext()
        }
    }

    fun closeClients() {
        held.forEach { [client, _] -> client.close() }
    }

    private suspend fun openNext() {
        val number = held.size + 1
        val session = HeldSession(number = number, screen = screen, problems = problems)
        held.add(element = session.client to session.serveIn(scope = scope, producer = producer))
        if (withTimeoutOrNull(timeout = answerLimit) { session.answered.await() } == null) {
            problems.report(problem = "session $number got no screen within $answerLimit")
        }
    }
}
