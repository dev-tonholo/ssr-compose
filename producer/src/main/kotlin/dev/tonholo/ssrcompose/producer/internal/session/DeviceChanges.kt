package dev.tonholo.ssrcompose.producer.internal.session

import dev.tonholo.ssrcompose.core.handshake.DeviceContext
import dev.tonholo.ssrcompose.producer.ProducerEvent
import kotlinx.coroutines.flow.MutableSharedFlow

private const val OUT_OF_BOUNDS_REASON = "a device value out of bounds"

/** Checks the values the app's device now has, and gives the latest to the open screen or to the next one. */
internal class DeviceChanges(
    initial: DeviceContext,
    private val events: MutableSharedFlow<ProducerEvent>,
    private val budget: TriggerBudget,
) {
    var latest: DeviceContext = initial
        private set

    /** Whether [device] is within its bounds. A refused one is reported while the budget allows. */
    fun admits(screen: String?, device: DeviceContext): Boolean {
        if (device.isWithinBounds()) return true
        if (budget.tryTake()) {
            events.tryEmit(value = ProducerEvent.MessageRefused(screen = screen, reason = OUT_OF_BOUNDS_REASON))
        }
        return false
    }

    fun apply(screen: OpenedScreen?, device: DeviceContext) {
        latest = device
        screen?.followDevice()
    }
}
