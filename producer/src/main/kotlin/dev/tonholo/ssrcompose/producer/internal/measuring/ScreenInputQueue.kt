package dev.tonholo.ssrcompose.producer.internal.measuring

import dev.tonholo.ssrcompose.core.message.ActionId
import dev.tonholo.ssrcompose.producer.internal.scene.SceneSetup
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.selects.SelectClause1

private const val MAX_QUEUED_TAPS = 100

/** A setup or a tap a screen is given. */
internal sealed interface ScreenInput {
    data class Resize(val setup: SceneSetup) : ScreenInput
    data class Tap(val action: ActionId) : ScreenInput
}

/**
 * The setups and taps a screen is given, from any thread, in the order they arrive. Of setups with no tap between them
 * only the newest waits, and at most [maxTaps] taps wait.
 */
internal class ScreenInputQueue(initial: SceneSetup, private val maxTaps: Int = MAX_QUEUED_TAPS) {
    private data class Inputs(val newestSetup: SceneSetup, val waiting: List<ScreenInput>)

    private val inputs = MutableStateFlow(value = Inputs(newestSetup = initial, waiting = emptyList()))
    private val wake = Channel<Unit>(capacity = Channel.CONFLATED)

    /** Select clause that fires when new inputs may be waiting. */
    val onWake: SelectClause1<Unit> get() = wake.onReceive

    val hasSetupWaiting: Boolean get() = inputs.value.waiting.any { input -> input is ScreenInput.Resize }

    fun offerSetup(setup: SceneSetup) {
        inputs.update { current ->
            val kept = if (current.waiting.lastOrNull() is ScreenInput.Resize) {
                current.waiting.dropLast(n = 1)
            } else {
                current.waiting
            }
            Inputs(newestSetup = setup, waiting = kept + ScreenInput.Resize(setup = setup))
        }
        wake.trySend(element = Unit)
    }

    /** Queues a tap on [action]. False when too many taps wait, and this one is dropped. */
    fun offerTap(action: ActionId): Boolean {
        val before = inputs.getAndUpdate { current ->
            if (current.hasRoomForTap()) {
                current.copy(waiting = current.waiting + ScreenInput.Tap(action = action))
            } else {
                current
            }
        }
        wake.trySend(element = Unit)
        return before.hasRoomForTap()
    }

    /** Takes what waits, in the order it arrived. */
    fun takeAll(): List<ScreenInput> {
        wake.tryReceive()
        return inputs.getAndUpdate { current -> current.copy(waiting = emptyList()) }.waiting
    }

    /** The newest setup, for a new scene to start with. No setup waits after this, and the taps still do. */
    fun takeNewestSetup(): SceneSetup = inputs.getAndUpdate { current ->
        current.copy(waiting = current.waiting.filterIsInstance<ScreenInput.Tap>())
    }.newestSetup

    private fun Inputs.hasRoomForTap(): Boolean = waiting.count { input -> input is ScreenInput.Tap } < maxTaps
}
