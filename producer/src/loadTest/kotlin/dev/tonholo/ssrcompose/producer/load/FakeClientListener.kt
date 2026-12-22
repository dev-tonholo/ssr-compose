package dev.tonholo.ssrcompose.producer.load

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.selects.select

internal class FakeClientListener : ClientListener {
    private val screens = Channel<ShownScreen>(capacity = Channel.UNLIMITED)
    private val problems = Channel<String>(capacity = Channel.UNLIMITED)

    override fun onScreen(client: LoadClient, shown: ShownScreen) {
        screens.trySend(shown)
    }

    override fun onProblem(client: LoadClient, problem: String) {
        problems.trySend(problem)
    }

    suspend fun nextScreen(): ShownScreen = select {
        screens.onReceive { it }
        problems.onReceive { problem -> error(problem) }
    }

    suspend fun nextProblem(): String = select {
        problems.onReceive { it }
        screens.onReceive { shown -> error("Got a screen with ${shown.texts} instead of a problem") }
    }
}
