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
import dev.tonholo.ssrcompose.consumer.internal.session.PendingDocument

internal const val PENDING_SLOT = "pending"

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
    private var slot: PrecomposedSlotHandle? = null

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

    /** Takes the latest pending document. One that replaces another goes into the same slot. */
    fun follow(next: PendingDocument?) {
        if (next == null) release()
        held = next
    }

    /** Composes and measures the held document now, so that it does not wait for a measure pass of the host. */
    suspend fun composeHeld() {
        val target = held ?: return
        val kept = slot
        if (kept != null) measureInALaterFrame(target = target, handle = kept) else composeAndMeasure(target = target)
    }

    private suspend fun composeAndMeasure(target: PendingDocument) {
        val handle = slots.precompose(slotId = PENDING_SLOT, content = content)
        slot = handle
        if (handle.placeablesCount > 0) {
            handle.premeasure(index = 0, constraints = Constraints())
        } else {
            measureInALaterFrame(target = target, handle = handle)
        }
    }

    /** For a slot that already exists. Its content takes the held document in the frame that this waits for. */
    private suspend fun measureInALaterFrame(target: PendingDocument, handle: PrecomposedSlotHandle) {
        withFrameNanos { }
        if (held === target && host.measuredByLayout !== target.measureKey) {
            offScreen?.forgetSlotSpaces?.invoke()
            host.measureAll(slot = handle)
        }
    }

    /** Disposes a slot that no layout took over. */
    fun release() {
        slot?.dispose()
        slot = null
    }
}
