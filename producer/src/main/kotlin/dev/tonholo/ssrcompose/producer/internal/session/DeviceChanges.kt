package dev.tonholo.ssrcompose.producer.internal.session

import dev.tonholo.ssrcompose.core.handshake.DeviceContext
import dev.tonholo.ssrcompose.producer.Consumer
import dev.tonholo.ssrcompose.producer.ProducerEvent
import kotlinx.coroutines.flow.MutableSharedFlow

private const val OUT_OF_BOUNDS_REASON = "a device value out of bounds"

/** Checks and applies the values the app's device now has. */
internal class DeviceChanges(
    private val consumer: Consumer,
    private val events: MutableSharedFlow<ProducerEvent>,
    private val budget: TriggerBudget,
) {
    /** Whether [device] is within its bounds. A refused one is reported while the budget allows. */
    fun admits(screen: String?, device: DeviceContext): Boolean {
        if (device.isWithinBounds()) return true
        if (budget.tryTake()) {
            events.tryEmit(ProducerEvent.MessageRefused(screen = screen, reason = OUT_OF_BOUNDS_REASON))
        }
        return false
    }

    /** Gives the session and its open [screen] the values of [device]. */
    fun apply(screen: OpenedScreen?, device: DeviceContext) {
        if (device == consumer.device) return
        screen?.contextChanged()
        consumer.device = device
        screen?.followDevice()
    }
}
