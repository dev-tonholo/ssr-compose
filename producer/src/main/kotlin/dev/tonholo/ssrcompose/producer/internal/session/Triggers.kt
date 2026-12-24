package dev.tonholo.ssrcompose.producer.internal.session

import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.producer.ProducerEvent
import kotlinx.coroutines.flow.MutableSharedFlow

private const val MAX_ACTION_ID_LENGTH = 32
private const val ACTION_ID_TOO_LONG_REASON = "an action ID too long"

/**
 * Decides which triggers of one conversation reach the open screen, and reports the others. One with an action ID that
 * is too long is reported only within the limit.
 */
internal class Triggers(private val budget: TriggerBudget, private val events: MutableSharedFlow<ProducerEvent>) {
    fun receive(screen: OpenedScreen?, message: ConsumerMessage.Trigger) {
        if (screen == null) return
        rejection(screen = screen, message = message)?.let { event -> events.tryEmit(value = event) }
    }

    private fun rejection(screen: OpenedScreen, message: ConsumerMessage.Trigger): ProducerEvent? {
        val action = message.action
        return when {
            action.value.length > MAX_ACTION_ID_LENGTH -> tooLong(screen = screen)
            !budget.tryTake() -> ProducerEvent.TriggerDropped(action = action, screen = screen.name)
            message.arguments.isNotEmpty() -> ProducerEvent.TriggerRefused(action = action, screen = screen.name)
            !screen.trigger(action = action) -> ProducerEvent.TriggerDropped(action = action, screen = screen.name)
            else -> null
        }
    }

    private fun tooLong(screen: OpenedScreen): ProducerEvent? {
        if (!budget.tryTake()) return null
        return ProducerEvent.MessageRefused(screen = screen.name, reason = ACTION_ID_TOO_LONG_REASON)
    }
}
