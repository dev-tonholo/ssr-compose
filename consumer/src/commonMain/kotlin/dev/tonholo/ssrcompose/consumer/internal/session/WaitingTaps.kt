package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.core.message.ActionId
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import kotlinx.coroutines.channels.Channel

private const val WAITING_TAPS_LIMIT = 32

/** The actions of the remote clicks the user tapped that still have to leave. A tap that finds it full is lost. */
internal class WaitingTaps {
    private val actions = Channel<ActionId>(capacity = WAITING_TAPS_LIMIT)

    fun add(action: ActionId) {
        actions.trySend(element = action)
    }

    fun clear() {
        do {
            val dropped = actions.tryReceive()
        } while (dropped.isSuccess)
    }

    /** Gives [send] a trigger for each action, one at a time and in the order of the taps, until cancelled. */
    suspend fun sendWith(send: suspend (ConsumerMessage.Trigger) -> Unit): Nothing {
        while (true) {
            send(ConsumerMessage.Trigger(action = actions.receive(), arguments = emptyList()))
        }
    }
}
