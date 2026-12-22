package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.producer.Producer
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private val endingLimit = 10.seconds

/**
 * Serves as [delegate] does, but the session of client [ending] is cancelled by [startEnding], or with
 * [endsAtItsScreen] just before its first screen arrives. It goes on ending until [release], or for 10 seconds.
 */
internal class SlowlyEndingProducer(
    private val delegate: Producer,
    private val ending: Int,
    private val endsAtItsScreen: Boolean = false,
) : Producer by delegate {
    private val endingSession = MutableStateFlow<Job?>(value = null)
    private val released = CompletableDeferred<Unit>()

    fun startEnding() {
        checkNotNull(endingSession.value) { "Session $ending is not served yet" }.cancel()
    }

    fun release() {
        released.complete(value = Unit)
    }

    override suspend fun serve(connection: Connection) {
        val client = connection as LoadClient
        if (client.number != ending) return delegate.serve(connection = client)
        endingSession.value = currentCoroutineContext().job
        try {
            delegate.serve(connection = if (endsAtItsScreen) EndingAtItsScreen(client = client) else client)
        } finally {
            withContext(context = NonCancellable) { withTimeoutOrNull(timeout = endingLimit) { released.await() } }
        }
    }

    private inner class EndingAtItsScreen(private val client: LoadClient) : Connection by client {
        private var frames = 0

        override suspend fun send(frame: ByteArray) {
            if (++frames == FRAMES_UNTIL_THE_FIRST_SCREEN) startEnding()
            client.send(frame = frame)
        }
    }

    private companion object {
        const val FRAMES_UNTIL_THE_FIRST_SCREEN = 2
    }
}
