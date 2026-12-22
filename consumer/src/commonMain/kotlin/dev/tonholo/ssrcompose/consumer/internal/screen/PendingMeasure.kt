package dev.tonholo.ssrcompose.consumer.internal.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.layout.SubcomposeLayoutState
import androidx.compose.ui.layout.SubcomposeLayoutState.PrecomposedSlotHandle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import dev.tonholo.ssrcompose.consumer.ScreenRendering
import dev.tonholo.ssrcompose.consumer.internal.document.AppliedDocument
import dev.tonholo.ssrcompose.consumer.internal.document.isMeasurableAt
import dev.tonholo.ssrcompose.consumer.internal.measure.MeasureCollector
import dev.tonholo.ssrcompose.consumer.internal.measure.MeasuredSizes
import dev.tonholo.ssrcompose.consumer.internal.measure.statesWrittenWhile
import dev.tonholo.ssrcompose.consumer.internal.session.PendingDocument
import kotlinx.coroutines.yield

internal const val PENDING_SLOT = "pending"

/** One turn starts the effects of the measured components. The second runs what they handed to a coroutine. */
private const val EFFECT_TURNS = 2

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
    private var waiting: PrecomposedSlotHandle? = null

    /** The one content object of the slot. */
    val content: @Composable () -> Unit = {
        val pending = document
        val current = rendering
        if (pending != null && current != null) {
            PendingScreen(
                pending = pending,
                shown = shown,
                rendering = current,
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

    /** Takes the latest pending document. [shown] is the document the session shows now. */
    suspend fun follow(next: PendingDocument?, shown: AppliedDocument?) {
        release()
        document = next
        if (next == null || !canMeasure(next = next, shown = shown)) {
            held = next
            return
        }
        var arrival: PrecomposedSlotHandle? = null
        var waits = false
        try {
            val written = measureOnce(onSlot = { slot -> arrival = slot })
            if (isPending(next)) {
                waits = !confirms(next = next, slot = arrival, shown = shown, written = written)
                if (!waits) onConfirmed(next.revision) else forgetSizesBefore(written = written, slot = arrival)
            }
        } finally {
            if (!waits) arrival?.dispose()
        }
        held = next.takeIf { waits }
        document = held
        waiting = arrival.takeIf { waits }
        if (waits) Snapshot.sendApplyNotifications()
    }

    /** Composes and measures the held document now, so that it does not wait for a measure pass of the host. */
    suspend fun composeHeld() {
        if (held == null || held !== document || waiting != null) return
        val written = measureOnce(onSlot = { slot -> waiting = slot })
        forgetSizesBefore(written = written, slot = waiting)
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

    /** A size from before a component wrote state may be old, and only a layout of the host can measure it again. */
    private fun forgetSizesBefore(written: List<Any>, slot: PrecomposedSlotHandle?) {
        val sizes = offScreen?.sizes ?: return
        if (slot != null && slot.placeablesCount > 0 && !written.all(sizes.owns)) sizes.forgetSizes()
    }

    /** Disposes a slot that no layout took over. */
    fun release() {
        waiting?.dispose()
        waiting = null
    }

    private fun canMeasure(next: PendingDocument, shown: AppliedDocument?): Boolean =
        shown === this.shown && density?.let { current -> next.applied.isMeasurableAt(density = current) } == true

    private fun AppliedDocument.isMeasurableAt(density: Density): Boolean = if (measurable.density == density.density) {
        measurable.isMeasurable
    } else {
        document.isMeasurableAt(density = density)
    }

    private fun confirms(
        next: PendingDocument,
        slot: PrecomposedSlotHandle?,
        shown: AppliedDocument?,
        written: List<Any>,
    ): Boolean {
        val tree = offScreen ?: return false
        return slot != null &&
            slot.placeablesCount > 0 &&
            shown === this.shown &&
            tree.problems.firstComponent(applied = next.applied) == null &&
            written.all(tree.sizes.owns) &&
            tree.collector.confirmNow()
    }

    private class OffScreenTree(
        val collector: MeasureCollector,
        val problems: PlacedProblems,
        val sizes: MeasuredSizes,
    )
}
