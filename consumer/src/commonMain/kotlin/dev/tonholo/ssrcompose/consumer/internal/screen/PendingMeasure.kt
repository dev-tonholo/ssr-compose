package dev.tonholo.ssrcompose.consumer.internal.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.layout.SubcomposeLayoutState
import androidx.compose.ui.layout.SubcomposeLayoutState.PrecomposedSlotHandle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import dev.tonholo.ssrcompose.consumer.ScreenRendering
import dev.tonholo.ssrcompose.consumer.internal.document.AppliedDocument
import dev.tonholo.ssrcompose.consumer.internal.measure.MeasureCollector
import dev.tonholo.ssrcompose.consumer.internal.measure.MeasuredSizes
import dev.tonholo.ssrcompose.consumer.internal.measure.statesWrittenWhile
import dev.tonholo.ssrcompose.consumer.internal.session.PendingDocument
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.yield

internal const val PENDING_SLOT = "pending"

/** A chance for the effects of the measured components to run, as best effort. An idle turn costs little. */
private const val EFFECT_TURNS = 8

/** The states that one [MeasuredSizes] writes. */
private const val OWN_STATES = 4

/** How often one held document is measured at most, while its components go on writing state. */
private const val MAX_MEASURES = 2

/** Holds the pending document for the off-screen tree, and measures it there when it arrives. */
@Stable
internal class PendingMeasure(
    private val isPending: (PendingDocument) -> Boolean,
    private val onConfirmed: (Long) -> Unit,
) {
    val slots = SubcomposeLayoutState()

    /** The document the off-screen tree goes on measuring in frames, or null. */
    var held: PendingDocument? by mutableStateOf(value = null)
        private set

    private var document: PendingDocument? by mutableStateOf(value = null)
    private var shown: AppliedDocument? by mutableStateOf(value = null, policy = referentialEqualityPolicy())
    private var rendering: ScreenRendering? by mutableStateOf(value = null, policy = referentialEqualityPolicy())
    private var density: Density? = null
    private var offScreen: OffScreenTree? = null
    private var slot: PrecomposedSlotHandle? = null
    private var measureAgain = false
    private var measuresOnArrival = 0
    private val sizesReady = MutableStateFlow(value = true)

    /** Belongs to the layout that owns [slots]. */
    val host = MeasureHost()

    /** Suspends while the sizes of the held document are not ready to be read. */
    private val awaitSizes: suspend () -> Unit = { sizesReady.first { ready -> ready } }

    /** The one content object of the slot. */
    val content: @Composable () -> Unit = {
        val pending = document
        val current = rendering
        if (pending != null && current != null) {
            PendingScreen(
                pending = pending,
                shown = shown,
                rendering = current,
                awaitSizes = awaitSizes,
                onComposed = { collector, problems, sizes ->
                    offScreen = OffScreenTree(collector = collector, problems = problems, sizes = sizes)
                },
            )
        }
    }

    /** Takes what the host was last composed with. */
    fun composedWith(shown: AppliedDocument?, rendering: ScreenRendering, density: Density) {
        this.shown = shown
        this.rendering = rendering
        this.density = density
    }

    /**
     * Takes the latest pending document. [shown] is the document the session shows now.
     * One that replaces another goes into the same slot, and is not decided on arrival.
     */
    suspend fun follow(next: PendingDocument?, shown: AppliedDocument?) {
        if (next == null) release()
        if (next == null || slot != null || !canMeasure(next = next, shown = shown)) {
            measureAgain = true
            measuresOnArrival = 0
            sizesReady.value = next == null
            document = next
            held = next
        } else {
            measureOnArrival(next = next)
        }
    }

    private suspend fun measureOnArrival(next: PendingDocument) {
        offScreen = null
        document = next
        var waits = false
        sizesReady.value = false
        try {
            lateinit var handle: PrecomposedSlotHandle
            val written = statesWrittenWhile(limit = OWN_STATES + 1) { handle = measureNewSlot() }
            measuresOnArrival = if (handle.placeablesCount > 0) 1 else 0
            if (isPending(next)) {
                waits = offScreen?.confirms(next = next, slot = handle, written = written) != true
                if (waits) {
                    measureAgain = forgetSizesOlderThan(written = written) || measuresOnArrival == 0
                } else {
                    onConfirmed(next.revision)
                }
            }
        } finally {
            if (!waits) release() else if (!measureAgain) sizesReady.value = true
        }
        held = next.takeIf { waits }
        document = held
        if (waits) Snapshot.sendApplyNotifications()
    }

    /** Composes and measures the held document now, so that it does not wait for a measure pass of the host. */
    suspend fun composeHeld() {
        val target = held?.takeIf { it === document } ?: return
        try {
            val kept = slot
            if (kept == null) {
                composeAndMeasure(target = target)
            } else if (measureAgain) {
                measureInALaterFrame(target = target, handle = kept, measured = measuresOnArrival)
            }
        } finally {
            if (held === target) sizesReady.value = true
        }
    }

    private suspend fun composeAndMeasure(target: PendingDocument) {
        lateinit var handle: PrecomposedSlotHandle
        val written = statesWrittenWhile(limit = OWN_STATES + 1) { handle = measureNewSlot() }
        val measures = if (handle.placeablesCount > 0) 1 else 0
        if (forgetSizesOlderThan(written = written) || measures == 0) {
            measureInALaterFrame(target = target, handle = handle, measured = measures)
        }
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

    /**
     * Measures [target] in later frames until a measure and its effect turns see no write from a component, a layout
     * measures it, or it was measured [MAX_MEASURES] times, [measured] of them before this call.
     */
    private suspend fun measureInALaterFrame(
        target: PendingDocument,
        handle: PrecomposedSlotHandle,
        measured: Int = 0,
    ) {
        var measures = measured
        do {
            val written = measureAfterFrame(target = target, handle = handle)
            measures++
        } while (measures < MAX_MEASURES && forgetSizesOlderThan(written = written))
    }

    /** Returns the states written by its measure and its effect turns, or none when a layout measures [target]. */
    private suspend fun measureAfterFrame(target: PendingDocument, handle: PrecomposedSlotHandle): List<Any> {
        if (host.measuredByLayout === target.measureKey) return emptyList()
        withFrameNanos { }
        return if (held === target && host.measuredByLayout !== target.measureKey) {
            offScreen?.sizes?.forgetSlotSpaces?.invoke()
            statesWrittenWhile(limit = OWN_STATES + 1) {
                host.measureAll(slot = handle)
                repeat(times = EFFECT_TURNS) { yield() }
            }
        } else {
            emptyList()
        }
    }

    /**
     * A size from before a component wrote state may be old. Only a measure in a later frame records it again.
     * It asks nothing of a handle, since the handle of a slot that a layout took over counts no placeables.
     */
    private fun forgetSizesOlderThan(written: List<Any>): Boolean {
        val sizes = offScreen?.sizes?.takeIf { !written.all(it.owns) } ?: return false
        sizesReady.value = false
        sizes.forgetSizes()
        host.measuredByLayout = null
        return true
    }

    /** Disposes a slot that no layout took over. */
    fun release() {
        slot?.dispose()
        slot = null
        offScreen = null
        sizesReady.value = true
    }

    private fun canMeasure(next: PendingDocument, shown: AppliedDocument?): Boolean {
        val checked = next.applied.measurable
        return shown === this.shown && checked.isMeasurable && checked.density == density?.density
    }
}

private class OffScreenTree(
    val collector: MeasureCollector,
    val problems: PlacedProblems,
    val sizes: MeasuredSizes,
)

private fun OffScreenTree.confirms(next: PendingDocument, slot: PrecomposedSlotHandle, written: List<Any>): Boolean =
    slot.placeablesCount > 0 &&
        problems.firstComponent(applied = next.applied) == null &&
        written.all(sizes.owns) &&
        collector.confirmNow()
