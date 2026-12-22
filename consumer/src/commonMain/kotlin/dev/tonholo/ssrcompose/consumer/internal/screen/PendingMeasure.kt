package dev.tonholo.ssrcompose.consumer.internal.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.layout.SubcomposeLayoutState
import androidx.compose.ui.layout.SubcomposeLayoutState.PrecomposedSlotHandle
import androidx.compose.ui.unit.Constraints
import dev.tonholo.ssrcompose.consumer.ScreenRendering
import dev.tonholo.ssrcompose.consumer.internal.document.AppliedDocument
import dev.tonholo.ssrcompose.consumer.internal.measure.MeasuredSizes
import dev.tonholo.ssrcompose.consumer.internal.measure.statesWrittenWhile
import dev.tonholo.ssrcompose.consumer.internal.session.PendingDocument
import kotlinx.coroutines.yield

internal const val PENDING_SLOT = "pending"

/** One turn starts the effects of the measured components. The second runs what they handed to a coroutine. */
private const val EFFECT_TURNS = 2

/** The states of one [MeasuredSizes] that measuring its tree writes. */
private const val OWN_STATES = 3

/** Holds the pending document for the off-screen tree. */
@Stable
internal class PendingMeasure {
    val slots = SubcomposeLayoutState()

    /** The document the off-screen tree measures in frames, or null. */
    var held: PendingDocument? by mutableStateOf(value = null)
        private set

    private var shown: AppliedDocument? by mutableStateOf(value = null, policy = referentialEqualityPolicy())
    private var rendering: ScreenRendering? by mutableStateOf(value = null, policy = referentialEqualityPolicy())
    private var offScreen: MeasuredSizes? = null
    private var waiting: PrecomposedSlotHandle? = null
    private var droppedSizes = false

    /** Belongs to the layout that owns [slots]. */
    val host = MeasureHost()

    /** The one content object of the slot. */
    val content: @Composable () -> Unit = {
        val pending = held
        val current = rendering
        if (pending != null && current != null) {
            PendingScreen(
                pending = pending,
                shown = shown,
                rendering = current,
                onComposed = { sizes -> offScreen = sizes },
            )
        }
    }

    /** Takes what the host was last composed with. */
    fun composedWith(shown: AppliedDocument?, rendering: ScreenRendering) {
        this.shown = shown
        this.rendering = rendering
    }

    /** Takes the latest pending document. */
    fun follow(next: PendingDocument?) {
        release()
        held = next
    }

    /** Composes and measures the held document now, so that it does not wait for a measure pass of the host. */
    suspend fun composeHeld() {
        val target = held
        if (target == null || waiting != null) return
        val written = measureOnce(onSlot = { slot -> waiting = slot })
        forgetSizesBefore(written = written, slot = waiting)
        measureInALaterFrame(target = target)
    }

    /** For a slot that a layout uses, and for dropped sizes. Writes are not tracked here, as in any later frame. */
    private suspend fun measureInALaterFrame(target: PendingDocument) {
        val slot = waiting ?: return
        if (slot.placeablesCount > 0 && !droppedSizes) return
        withFrameNanos { }
        if (held === target && host.measuredByLayout !== target) host.measureAll(slot = slot)
    }

    private suspend fun measureOnce(onSlot: (PrecomposedSlotHandle) -> Unit): List<Any> =
        statesWrittenWhile(limit = OWN_STATES + 1) {
            val slot = slots.precompose(slotId = PENDING_SLOT, content = content)
            onSlot(slot)
            if (slot.placeablesCount > 0) {
                slot.premeasure(index = 0, constraints = Constraints())
                repeat(times = EFFECT_TURNS) { yield() }
            }
        }

    /** A size from before a component wrote state may be old. Only a measure in a later frame records it again. */
    private fun forgetSizesBefore(written: List<Any>, slot: PrecomposedSlotHandle?) {
        val sizes = offScreen ?: return
        droppedSizes = slot != null && slot.placeablesCount > 0 && !written.all(sizes.owns)
        if (droppedSizes) sizes.forgetSizes()
    }

    /** Disposes a slot that no layout took over. */
    fun release() {
        waiting?.dispose()
        waiting = null
        droppedSizes = false
    }
}
