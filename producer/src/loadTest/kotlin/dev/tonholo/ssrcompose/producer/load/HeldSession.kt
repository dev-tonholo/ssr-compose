package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.producer.Producer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlin.time.ComparableTimeMark
import kotlin.time.TimeSource

/** One fake app and what it tells the run. */
internal class HeldSession(
    val number: Int,
    screen: LoadScreen,
    private val problems: Problems,
    timeSource: TimeSource.WithComparableMarks,
) : ClientListener {
    val client = LoadClient(number = number, screen = screen, listener = this, timeSource = timeSource)

    /** Completes with when the first screen arrived, or with null at the first problem of this session. */
    val answered = CompletableDeferred<ComparableTimeMark?>()

    /** Serves the session in [scope], which must not fail when one of its children does. */
    fun serveIn(scope: CoroutineScope, producer: Producer): Job {
        val serving = scope.async { producer.serve(connection = client) }
        serving.invokeOnCompletion { cause ->
            val why = cause?.let { ": $it" }.orEmpty()
            onProblem(client = client, problem = "session $number ended early$why")
        }
        client.introduce()
        return serving
    }

    override fun onScreen(client: LoadClient, shown: ShownScreen) {
        answered.complete(value = shown.arrived)
    }

    override fun onProblem(client: LoadClient, problem: String) {
        problems.report(problem = problem)
        answered.complete(value = null)
    }
}
