package dev.tonholo.ssrcompose.producer.internal.session

import dev.tonholo.ssrcompose.producer.internal.LiveScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.launch

/** One open screen and the child that collects its frames. */
internal class OpenedScreen(
    val name: String,
    screen: LiveScreen,
    scope: CoroutineScope,
) {
    private val frames = Channel<ScreenEvent>(capacity = Channel.CONFLATED)
    private val collecting = scope.launch {
        screen.frames().collect { frame -> frames.send(element = ScreenEvent.Frame(frame = frame)) }
    }

    val events: ReceiveChannel<ScreenEvent> get() = frames

    /** Stops collecting and waits for the screen to dispose. */
    suspend fun close() {
        collecting.cancelAndJoin()
        frames.cancel()
    }

    /** Stops collecting while the session's scope is closing. */
    fun cancel() {
        collecting.cancel()
        frames.cancel()
    }
}
