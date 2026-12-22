package dev.tonholo.ssrcompose.consumer.internal.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ControlledComposition
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.currentComposer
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
import dev.tonholo.ssrcompose.consumer.internal.document.isMeasurableAt
import dev.tonholo.ssrcompose.consumer.internal.measure.MeasureCollector
import dev.tonholo.ssrcompose.consumer.internal.measure.MeasuredSizes
import dev.tonholo.ssrcompose.consumer.internal.measure.StateWrites
import dev.tonholo.ssrcompose.consumer.internal.measure.statesWrittenWhile
import dev.tonholo.ssrcompose.consumer.internal.session.PendingDocument
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.yield

internal const val PENDING_SLOT = "pending"

/** The first turn starts the effects, each later one runs one more coroutine handoff, and an idle turn costs little. */
private const val EFFECT_TURNS = 8

/** The states of one [MeasuredSizes] that measuring its tree writes. */
private const val OWN_STATES = 3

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
    private var hostComposition: ControlledComposition? = null
    private var slotComposition: ControlledComposition? = null
    private var measureAgain = false
    private val sizesReady = MutableStateFlow(value = true)

    /** Belongs to the layout that owns [slots]. */
    val host = MeasureHost()

    /** Suspends while the sizes of the held document are not ready to be read. */
    private val awaitSizes: suspend () -> Unit = { sizesReady.first { ready -> ready } }

    /** The one content object of the slot. */
    val content: @Composable () -> Unit = {
        val composition = currentComposer.composition
        SideEffect { slotComposition = composition }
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
    fun composedWith(
        shown: AppliedDocument?,
        rendering: ScreenRendering,
        density: Density,
        composition: ControlledComposition,
    ) {
        hostComposition = composition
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
            sizesReady.value = slot == null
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
        var dropped = false
        sizesReady.value = false
        try {
            lateinit var handle: PrecomposedSlotHandle
            val written = statesWrittenWhile(limit = OWN_STATES + 1) { handle = measureNewSlot(writes = this) }
            if (isPending(next)) {
                waits = offScreen?.confirms(next = next, slot = handle, written = written) != true
                if (!waits) onConfirmed(next.revision) else dropped = dropSizesOlderThan(written, handle)
                measureAgain = dropped || handle.placeablesCount == 0
            }
        } finally {
            if (!waits) release() else if (!dropped) sizesReady.value = true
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
                measureInALaterFrame(target = target, handle = kept)
            }
        } finally {
            if (held === target) sizesReady.value = true
        }
    }

    private suspend fun composeAndMeasure(target: PendingDocument) {
        lateinit var handle: PrecomposedSlotHandle
        val written = statesWrittenWhile(limit = OWN_STATES + 1) { handle = measureNewSlot(writes = this) }
        val dropped = dropSizesOlderThan(written = written, handle = handle)
        if (dropped || handle.placeablesCount == 0) measureInALaterFrame(target = target, handle = handle)
    }

    private suspend fun measureNewSlot(writes: StateWrites): PrecomposedSlotHandle {
        slotComposition = null
        val handle = writes.composing(isRead = ::isReadByComposition) {
            slots.precompose(slotId = PENDING_SLOT, content = content)
        }
        slot = handle
        if (handle.placeablesCount > 0) {
            handle.premeasure(index = 0, constraints = Constraints())
            repeat(times = EFFECT_TURNS) { yield() }
        }
        return handle
    }

    private fun isReadByComposition(state: Any): Boolean =
        listOf(hostComposition, slotComposition).any { composition -> composition?.hasNotRead(state = state) != true }

    /** For a slot that already exists, and for dropped sizes. Writes are not tracked here, as in any later frame. */
    private suspend fun measureInALaterFrame(target: PendingDocument, handle: PrecomposedSlotHandle) {
        if (host.measuredByLayout === target) return
        withFrameNanos { }
        if (held === target && host.measuredByLayout !== target) host.measureAll(slot = handle)
    }

    /** A size from before a component wrote state may be old. Only a measure in a later frame records it again. */
    private fun dropSizesOlderThan(written: List<Any>, handle: PrecomposedSlotHandle): Boolean {
        val sizes = offScreen?.sizes?.takeIf { handle.placeablesCount > 0 && !written.all(it.owns) } ?: return false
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

    private fun canMeasure(next: PendingDocument, shown: AppliedDocument?): Boolean =
        shown === this.shown && density?.let { current -> next.applied.isMeasurableAt(density = current) } == true
}

/** A composition that waits to run again no longer says what it read. */
private fun ControlledComposition.hasNotRead(state: Any): Boolean =
    !hasInvalidations && !observesAnyOf(values = setOf(state))

private class OffScreenTree(
    val collector: MeasureCollector,
    val problems: PlacedProblems,
    val sizes: MeasuredSizes,
)

private fun AppliedDocument.isMeasurableAt(density: Density): Boolean = if (measurable.density == density.density) {
    measurable.isMeasurable
} else {
    document.isMeasurableAt(density = density)
}

private fun OffScreenTree.confirms(next: PendingDocument, slot: PrecomposedSlotHandle, written: List<Any>): Boolean =
    slot.placeablesCount > 0 &&
        problems.firstComponent(applied = next.applied) == null &&
        written.all(sizes.owns) &&
        collector.confirmNow()
