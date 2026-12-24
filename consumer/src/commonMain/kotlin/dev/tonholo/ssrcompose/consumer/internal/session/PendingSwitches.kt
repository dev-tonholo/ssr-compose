package dev.tonholo.ssrcompose.consumer.internal.session

import androidx.annotation.MainThread
import dev.tonholo.ssrcompose.consumer.internal.document.SwitcherChoices
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import kotlinx.coroutines.channels.Channel

/** The [choices] the user made in the switchers of one screen, and those that still have to leave. */
@MainThread
internal class PendingSwitches {
    val choices = SwitcherChoices()
    private val waiting = LinkedHashMap<Int, Int>()
    private val added = Channel<Unit>(capacity = Channel.CONFLATED)

    fun add(switcher: Int, variant: Int) {
        waiting[switcher] = variant
        added.trySend(element = Unit)
    }

    fun clear() {
        keepOnly(switchers = emptySet())
    }

    /** Drops the choices, waiting or not, of each switcher that is not in [switchers]. */
    fun keepOnly(switchers: Set<Int>) {
        waiting.keys.retainAll(elements = switchers)
        choices.keepOnly(switchers = switchers)
    }

    /**
     * Gives [send] the latest variant of each switcher that waits, one at a time and in the order the switchers
     * started to wait, until cancelled.
     */
    suspend fun sendWith(send: suspend (ConsumerMessage.Switched) -> Unit): Nothing {
        while (true) {
            added.receive()
            while (waiting.isNotEmpty()) {
                val switcher = waiting.keys.first()
                val variant = checkNotNull(value = waiting.remove(key = switcher))
                send(ConsumerMessage.Switched(switcher = switcher, variant = variant))
            }
        }
    }
}

/**
 * Sends that [switcher] now shows [variant]. A choice counts only while a screen is shown. While it waits to leave, a
 * newer one of the same switcher replaces it.
 */
@MainThread
internal fun ConsumerSession.switched(switcher: Int, variant: Int) {
    if (state.value is SessionState.Showing) switches.add(switcher = switcher, variant = variant)
}
