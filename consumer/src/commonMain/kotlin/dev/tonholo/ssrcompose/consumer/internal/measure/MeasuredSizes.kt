package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.runtime.Composable
import androidx.compose.runtime.IntState
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import dev.tonholo.ssrcompose.consumer.internal.document.SlotCopy
import dev.tonholo.ssrcompose.consumer.internal.document.SlotSpaceReporter
import dev.tonholo.ssrcompose.core.document.DocumentNode
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel

/** Latest component sizes, live slot spaces, and composed component ids for one tree. */
internal class MeasuredSizes(
    private val documentDensity: State<Float>? = null,
    private val stateLed: State<StateLedMeasurementState?>? = null,
) : SlotSpaceReporter {
    private val sizes = HashMap<Int, ComponentSize>()
    private val measureRound = mutableIntStateOf(value = 0)
    private val slotSpaces = LiveSlotSpaces()
    val slotLocals = LiveSlotLocals()
    private val composedCounts = mutableStateMapOf<Int, Int>()
    private val changedIds = LinkedHashSet<Int>()
    private val changed = Channel<Unit>(capacity = Channel.CONFLATED)
    val changes: ReceiveChannel<Unit> get() = changed

    val composedIds: Set<Int> get() = composedCounts.keys

    /** Drops every slot space. A slot has one again once it is measured again. */
    val forgetSlotSpaces: () -> Unit = { slotSpaces.forget() }

    /** Tells whether a state is one of the four states this class writes. */
    val owns: (state: Any) -> Boolean = { state ->
        state === composedCounts || state === measureRound || slotSpaces.owns(state) || slotLocals.owns(state)
    }

    /** Drops every size and slot space, and has the next layout that reaches them record them again. */
    val forgetSizes: () -> Unit = {
        sizes.clear()
        forgetSlotSpaces()
        measureRound.intValue++
    }

    /** The ids that currently have a recorded size in this tree. */
    val measuredIds: Set<Int>
        get() = sizes.keys.toSet()

    /** Returns and clears the pending component ids in order of first change. */
    fun takeChangedIds(): List<Int> {
        changed.tryReceive()
        return changedIds.toList().also { changedIds.clear() }
    }

    /** Marks component [id] as composed in this tree. */
    fun componentComposed(id: Int) {
        composedCounts[id] = (composedCounts[id] ?: 0) + 1
    }

    /** Marks component [id] as no longer composed, clearing its size when no copies remain. */
    fun componentGone(id: Int) {
        val count = composedCounts[id] ?: return
        if (count <= 1) {
            composedCounts.remove(key = id)
            sizes.remove(key = id)
            notifyChanged(id = id)
        } else {
            composedCounts[id] = count - 1
        }
    }

    /** Returns the latest pixel size measured at [density] for the content of [node], or null if none. */
    fun sizeOf(node: DocumentNode.Component, density: Float): IntSize? {
        val measured = sizes[node.id] ?: return null
        return measured.size.takeIf {
            measured.density == density && measured.node.hasSameMeasuringContent(other = node)
        }
    }

    fun measuredInGeneration(id: Int, generation: Long) = sizes[id]?.generation == generation

    /** Returns the live slot spaces of component [componentId], preferring spaces matching [isDocumentSpace]. */
    fun spacesOf(
        componentId: Int,
        isDocumentSpace: (slot: String, space: Constraints) -> Boolean,
    ): Map<String, Constraints> = slotSpaces.spacesOf(componentId = componentId, isDocumentSpace = isDocumentSpace)

    /** The locals of the live slot copy whose reported space takes precedence. */
    fun localsOf(componentId: Int, slot: String, matches: (Constraints) -> Boolean) =
        slotSpaces.copyOf(componentId = componentId, slot = slot, matches = matches)?.let(slotLocals::get)

    /** Records that [node] measured [size] in pixels at [density]. */
    fun componentMeasured(node: DocumentNode.Component, size: IntSize, density: Float) {
        measureRound.remeasureCallerOnChange()
        sizes[node.id] = ComponentSize(
            node = node,
            size = size,
            density = documentDensity?.value ?: density,
            generation = stateLed?.value?.generation(),
        )
        notifyChanged(id = node.id)
    }

    override fun slotMeasured(copy: SlotCopy, constraints: Constraints) {
        measureRound.remeasureCallerOnChange()
        slotSpaces.measured(copy = copy, constraints = constraints)
        notifyChanged(id = copy.componentId)
    }

    override fun slotGone(copy: SlotCopy) {
        slotLocals.gone(copy = copy)
        if (!slotSpaces.gone(copy = copy)) return
        notifyChanged(id = copy.componentId)
    }

    private fun notifyChanged(id: Int) {
        changedIds.add(element = id)
        changed.trySend(element = Unit)
    }
}

/**
 * Compose runs a measure block again when a state it read changes. This reads the state for that reason only, so the
 * value is not used. Without the read, a component or slot whose layout did not change would not be recorded again
 * after [MeasuredSizes.forgetSizes].
 */
private fun IntState.remeasureCallerOnChange() {
    intValue
}

/** Keeps sizes in pixels for the tree's document density, including measures in slot locals. */
@Composable
internal fun rememberMeasuredSizes(stateLed: StateLedMeasurementState? = null): MeasuredSizes {
    val density = rememberUpdatedState(newValue = LocalDensity.current.density)
    val tracking = rememberUpdatedState(newValue = stateLed)
    return remember { MeasuredSizes(documentDensity = density, stateLed = tracking) }
}

private data class ComponentSize(
    val node: DocumentNode.Component,
    val size: IntSize,
    val density: Float,
    val generation: Long?,
)

private fun DocumentNode.Component.hasSameMeasuringContent(other: DocumentNode.Component): Boolean =
    this === other ||
        (name == other.name &&
            values == other.values &&
            callbacks == other.callbacks &&
            slots == other.slots &&
            minWidth == other.minWidth &&
            minHeight == other.minHeight &&
            maxWidth == other.maxWidth &&
            maxHeight == other.maxHeight)
