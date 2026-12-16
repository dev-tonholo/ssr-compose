package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.runtime.State
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.selects.select

/** The shown sizes and, during a pending revision, the off-screen sizes and their ownership. */
internal class MeasureSources(
    private val shown: MeasuredSizes,
    private val pending: PendingMeasurements? = null,
    private val stateLed: StateLedMeasurementState? = null,
) {
    /** Sizes and ownership for the pending tree. */
    class PendingMeasurements(val sizes: MeasuredSizes, val owners: State<ComponentOwners>)

    /** The pixel size and the tree that holds its slot spaces. */
    class MeasuredNode(val size: IntSize, val source: MeasuredSizes, val slotReference: DocumentNode.Component)

    fun shownMeasuredIds(): Set<Int> = shown.measuredIds

    fun pendingMeasuredIds(): Set<Int> = pending?.sizes?.measuredIds.orEmpty()

    suspend fun awaitChange(shownChanges: ReceiveChannel<Unit>) = select<Unit> {
        shownChanges.onReceive {}
        shown.changes.onReceive {}
        pending?.let { it.sizes.changes.onReceive {} }
    }

    fun takeChangedIds(): Collection<Int> {
        val shownIds = shown.takeChangedIds()
        return pending?.let { shownIds.union(other = it.sizes.takeChangedIds()) } ?: shownIds
    }

    fun observeShown(ids: Collection<Int>, latest: Map<Int, DocumentNode.Component>, density: Density) {
        val tracking = stateLed ?: return
        val owners = pending?.owners?.value
        val generation = tracking.generation()
        for (id in ids) {
            val node = (if (owners == null) latest[id] else owners.composedShownNode(id = id)) ?: continue
            tracking.components.observe(node = node, generation = generation) {
                shown.sizeOf(node = node, density = density.density)?.let { size ->
                    cappedMeasurement(
                        node = node,
                        size = size,
                        slots = shown.spacesMatching(node = node, density = density),
                        density = density,
                    )
                }
            }
        }
    }

    fun measurementOf(node: DocumentNode.Component, density: Float): MeasuredNode? {
        val owners = pending?.owners?.value
        val shownNode = owners?.shownNode(id = node.id)
        val source = if (pending == null || shownNode != null) shown else pending.sizes
        val size = source.sizeOf(node = shownNode ?: node, density = density) ?: return null
        val slotReference = shownNode?.takeIf { owners.isStateLed(id = node.id) } ?: node
        return MeasuredNode(size = size, source = source, slotReference = slotReference)
    }

    fun confirmedMeasurementOf(
        node: DocumentNode.Component,
        density: Density,
        toPixels: (Float) -> Int,
    ): MeasuredNode? {
        val owners = pending?.owners?.value
        val shownNode = owners?.shownNode(id = node.id)
        val matchesInput = shownNode == null ||
            shownNode === node ||
            shownNode.hasSameInputAs(other = node, toPixels = toPixels)
        val source = if (pending == null || shownNode != null) shown else pending.sizes
        val size = if (matchesInput) source.sizeOf(node = shownNode ?: node, density = density.density) else null
        return size?.let { measuredSize -> MeasuredNode(size = measuredSize, source = source, slotReference = node) }
    }

    fun refreshShownBaseline(source: MeasuredSizes, measurement: Measurement) {
        val tracking = stateLed ?: return
        if (source !== shown) return
        val generation = tracking.generation()
        if (shown.measuredInGeneration(id = measurement.id, generation = generation)) {
            tracking.components.refreshBaseline(measurement = measurement, generation = generation)
        }
    }
}
