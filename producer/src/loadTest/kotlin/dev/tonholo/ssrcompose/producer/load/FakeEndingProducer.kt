package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.producer.Producer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

/**
 * Serves as [delegate] does, but the session of client [ending] stops after its first screen and then runs [end].
 * It stops once the next session is asked for, and later sessions are served once it is over, so a run always sees
 * the same number of them.
 */
internal class FakeEndingProducer(
    private val delegate: Producer,
    private val ending: Int,
    private val end: () -> Unit,
) : Producer by delegate {
    private val endingSession = CompletableDeferred<Job>()
    private val nextAsked = CompletableDeferred<Unit>()

    override suspend fun serve(connection: Connection) {
        val client = connection as LoadClient
        if (client.number == ending) return serveOneScreen(client = client)
        if (client.number > ending) {
            nextAsked.complete(value = Unit)
            endingSession.await().join()
        }
        delegate.serve(connection = client)
    }

    private suspend fun serveOneScreen(client: LoadClient) {
        endingSession.complete(value = currentCoroutineContext().job)
        val recording = RecordingClient(client = client)
        coroutineScope {
            val serving = launch { delegate.serve(connection = recording) }
            repeat(times = FRAMES_UNTIL_THE_FIRST_SCREEN) { recording.frames.receive() }
            nextAsked.await()
            serving.cancel()
        }
        end()
    }

    private companion object {
        const val FRAMES_UNTIL_THE_FIRST_SCREEN = 2
    }
}
