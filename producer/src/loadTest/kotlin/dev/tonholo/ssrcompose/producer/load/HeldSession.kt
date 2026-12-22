package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.producer.Producer
import kotlin.time.ComparableTimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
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

    private val shownCount = MutableStateFlow(value = 0)
    private val awaited = MutableStateFlow<Awaited?>(value = null)

    /**
     * Completes with the time a screen arrives that shows a higher count than the one shown now, or with null at a
     * problem of this session.
     */
    fun nextCount(): Deferred<ComparableTimeMark?> {
        val next = Awaited(above = shownCount.value)
        awaited.value = next
        return next.arrived
    }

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
        val count = shown.texts.firstNotNullOfOrNull(String::shownCount) ?: return
        shownCount.value = count
        awaited.value?.takeIf { count > it.above }?.arrived?.complete(value = shown.arrived)
    }

    override fun onProblem(client: LoadClient, problem: String) {
        problems.report(problem = problem)
        answered.complete(value = null)
        awaited.value?.arrived?.complete(value = null)
    }

    private fun ended(cause: Throwable?) {
        if (closing.value) return
        val why = cause?.let { ": $it" }.orEmpty()
        onProblem(client = client, problem = "session $number ended early$why")
    }

    private class Awaited(val above: Int) {
        val arrived = CompletableDeferred<ComparableTimeMark?>()
    }
}
