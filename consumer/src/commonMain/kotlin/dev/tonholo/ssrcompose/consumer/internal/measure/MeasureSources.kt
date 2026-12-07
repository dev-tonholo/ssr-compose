package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.runtime.State
import androidx.compose.ui.unit.IntSize
import dev.tonholo.ssrcompose.core.document.DocumentNode
import kotlinx.coroutines.selects.select

/** The shown sizes and, during a pending revision, the off-screen sizes and their ownership. */
internal class MeasureSources(
    private val shown: MeasuredSizes,
    private val pending: PendingMeasurements? = null,
) {
    /** Sizes and ownership for the pending tree. */
    class PendingMeasurements(val sizes: MeasuredSizes, val owners: State<ComponentOwners>)

    /** The pixel size and the tree that holds its slot spaces. */
    class MeasuredNode(val size: IntSize, val source: MeasuredSizes)

    fun replayIds(): Set<Int> = shown.measuredIds + pending?.sizes?.measuredIds.orEmpty()

    suspend fun awaitChange() = select<Unit> {
        shown.changes.onReceive {}
        pending?.let { it.sizes.changes.onReceive {} }
    }

    fun takeChangedIds(): Collection<Int> {
        val shownIds = shown.takeChangedIds()
        return pending?.let { shownIds.union(other = it.sizes.takeChangedIds()) } ?: shownIds
    }

    fun measurementOf(node: DocumentNode.Component, density: Float): MeasuredNode? {
        val shownNode = pending?.owners?.value?.shownNode(id = node.id)
        val source = if (pending == null || shownNode != null) shown else pending.sizes
        val size = source.sizeOf(node = shownNode ?: node, density = density) ?: return null
        return MeasuredNode(size = size, source = source)
    }
}
