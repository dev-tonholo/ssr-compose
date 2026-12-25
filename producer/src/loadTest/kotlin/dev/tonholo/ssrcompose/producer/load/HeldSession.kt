package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.producer.Producer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlin.time.ComparableTimeMark
import kotlin.time.TimeSource

/** One fake app and what it tells the run. */
internal class HeldSession(
    val number: Int,
    screen: LoadScreen,
    private val problems: Problems,
    timeSource: TimeSource.WithComparableMarks,
    answer: UpdateAnswer? = null,
) : ClientListener {
    val client = LoadClient(
        number = number,
        screen = screen,
        listener = this,
        timeSource = timeSource,
        answer = answer,
    )

    /** Completes with when the first screen arrived, or with null at the first problem of this session. */
    val answered = CompletableDeferred<ComparableTimeMark?>()

    private val latest = MutableStateFlow(value = CountShown(count = 0, arrived = null))
    private val updates = MutableStateFlow(value = 0)

    fun hasCount(count: Int): Boolean = latest.value.count >= count

    /** Returns when the first screen with [count] or more arrived, or null at a problem of this session. */
    suspend fun awaitCount(count: Int): ComparableTimeMark? = latest.first { it.count >= count }.arrived

    fun updateCount(): Int = updates.value

    suspend fun awaitUpdates(target: Int) {
        updates.first { it >= target }
    }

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
        if (!answered.isCompleted) {
            answered.complete(value = shown.arrived)
        } else {
            updates.update { it + 1 }
        }
        val count = shown.texts.firstNotNullOfOrNull(String::shownCount) ?: return
        latest.update { if (count > it.count) CountShown(count = count, arrived = shown.arrived) else it }
    }

    override fun onProblem(client: LoadClient, problem: String) {
        problems.report(problem = problem)
        answered.complete(value = null)
        latest.value = CountShown(count = Int.MAX_VALUE, arrived = null)
        updates.value = Int.MAX_VALUE
    }

    private data class CountShown(val count: Int, val arrived: ComparableTimeMark?)
}
