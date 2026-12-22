package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.producer.Producer
import kotlin.time.ComparableTimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow

/** One fake app and the session that serves it. */
internal class HeldSession(
    val number: Int,
    screen: LoadScreen,
    private val problems: Problems,
    timeSource: TimeSource.WithComparableMarks = TimeSource.Monotonic,
    clientWork: ClientWork = ClientWork(),
) : ClientListener {
    private val client = LoadClient(
        number = number,
        screen = screen,
        listener = this,
        timeSource = timeSource,
        clientWork = clientWork,
    )
    private val closing = MutableStateFlow(value = false)

    /** Completes with the time the first screen arrived, or with null at a first problem that came before it. */
    val answered = CompletableDeferred<ComparableTimeMark?>()

    /** Serves the session in [scope], which must not fail when one of its children does. */
    fun serveIn(scope: CoroutineScope, producer: Producer): Job {
        val serving = scope.async { producer.serve(connection = client) }
        serving.invokeOnCompletion { cause -> ended(cause = cause) }
        client.introduce()
        return serving
    }

    fun close() {
        closing.value = true
        client.close()
    }

    override fun onScreen(client: LoadClient, shown: ShownScreen) {
        answered.complete(value = shown.arrived)
    }

    override fun onProblem(client: LoadClient, problem: String) {
        problems.report(problem = problem)
        answered.complete(value = null)
    }

    private fun ended(cause: Throwable?) {
        if (closing.value) return
        val why = cause?.let { ": $it" }.orEmpty()
        onProblem(client = client, problem = "session $number ended early$why")
    }
}
