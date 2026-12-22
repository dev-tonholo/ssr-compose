package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.producer.Producer
import kotlin.coroutines.cancellation.CancellationException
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
) : ClientListener {
    private val client = LoadClient(number = number, screen = screen, listener = this)
    private val closing = MutableStateFlow(value = false)

    /** Completes with the first screen, or with the first problem of this session. */
    val answered = CompletableDeferred<Unit>()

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
        answered.complete(value = Unit)
    }

    override fun onProblem(client: LoadClient, problem: String) {
        problems.report(problem = problem)
        answered.complete(value = Unit)
    }

    private fun ended(cause: Throwable?) {
        if (closing.value || cause is CancellationException) return
        val why = cause?.let { ": $it" }.orEmpty()
        onProblem(client = client, problem = "session $number ended early$why")
    }
}
