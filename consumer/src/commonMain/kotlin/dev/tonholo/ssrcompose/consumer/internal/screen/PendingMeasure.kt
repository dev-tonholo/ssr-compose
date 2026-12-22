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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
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
    private var slot: PrecomposedSlotHandle? = null
    private val sizesReady = MutableStateFlow(value = true)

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
                awaitSizes = ::awaitSizes,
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
        sizesReady.value = slot == null
        held = next
    }

    /** Suspends while the sizes of the held document are not ready to be read. */
    suspend fun awaitSizes() {
        sizesReady.first { ready -> ready }
    }

    /** Composes and measures the held document now, so that it does not wait for a measure pass of the host. */
    suspend fun composeHeld() {
        val target = held ?: return
        try {
            val kept = slot
            if (kept != null) measureInALaterFrame(target = target, handle = kept) else composeAndMeasure(target)
        } finally {
            if (held === target) sizesReady.value = true
        }
    }

    private suspend fun composeAndMeasure(target: PendingDocument) {
        lateinit var handle: PrecomposedSlotHandle
        val written = statesWrittenWhile(limit = OWN_STATES + 1) { handle = measureNewSlot() }
        val dropped = dropSizesOlderThan(written = written, handle = handle)
        if (dropped || handle.placeablesCount == 0) measureAfterFrame(target = target, handle = handle)
    }

    private suspend fun measureNewSlot(): PrecomposedSlotHandle {
        val handle = slots.precompose(slotId = PENDING_SLOT, content = content)
        slot = handle
        if (handle.placeablesCount > 0) {
            handle.premeasure(index = 0, constraints = Constraints())
            repeat(times = EFFECT_TURNS) { yield() }
        }
        return handle
    }

    /** For a slot that already exists. It measures once more when a component wrote state in the first measure. */
    private suspend fun measureInALaterFrame(target: PendingDocument, handle: PrecomposedSlotHandle) {
        val written = measureAfterFrame(target = target, handle = handle, effectTurns = EFFECT_TURNS)
        if (forgetSizesOlderThan(written = written)) {
            host.measuredByLayout = null
            measureAfterFrame(target = target, handle = handle)
        }
    }

    /**
     * Returns the states written while it measured and in the [effectTurns] after it, or none when a layout measures
     * [target].
     */
    private suspend fun measureAfterFrame(
        target: PendingDocument,
        handle: PrecomposedSlotHandle,
        effectTurns: Int = 0,
    ): List<Any> {
        if (host.measuredByLayout === target) return emptyList()
        withFrameNanos { }
        return if (held === target && host.measuredByLayout !== target) {
            statesWrittenWhile(limit = OWN_STATES + 1) {
                host.measureAll(slot = handle)
                repeat(times = effectTurns) { yield() }
            }
        } else {
            emptyList()
        }
    }

    /** Also for a slot that a layout took over, whose handle counts no placeables. */
    private fun forgetSizesOlderThan(written: List<Any>): Boolean {
        val sizes = offScreen?.takeIf { !written.all(it.owns) } ?: return false
        sizesReady.value = false
        sizes.forgetSizes()
        return true
    }

    /** A size from before a component wrote state may be old. Only a measure in a later frame records it again. */
    private fun dropSizesOlderThan(written: List<Any>, handle: PrecomposedSlotHandle): Boolean {
        val sizes = offScreen?.takeIf { handle.placeablesCount > 0 && !written.all(it.owns) } ?: return false
        sizesReady.value = false
        sizes.forgetSizes()
        return true
    }

    /** Disposes a slot that no layout took over. */
    fun release() {
        slot?.dispose()
        slot = null
        sizesReady.value = true
    }
}
