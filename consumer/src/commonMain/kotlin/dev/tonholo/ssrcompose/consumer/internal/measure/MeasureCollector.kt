package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.internal.document.allChildren
import dev.tonholo.ssrcompose.consumer.internal.document.depthFirst
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.MAX_MEASUREMENT_DP
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import kotlinx.coroutines.channels.Channel

/**
 * Collects component sizes measured during layout and sends differing ones once per frame for [revision].
 */
internal class MeasureCollector(
    private val revision: Long,
    document: ScreenDocument,
    private val density: Density,
    private val send: (revision: Long, components: List<Measurement>) -> Unit,
) {
    private val componentsById: Map<Int, DocumentNode.Component> = indexComponents(document = document)
    private val sizes = HashMap<Int, IntSize>()
    private val dirtyIds = LinkedHashSet<Int>()
    private val lastSent = HashMap<Int, Measurement>()
    private val wakeups = Channel<Unit>(capacity = Channel.CONFLATED)

    /** Records that component [id] measured [size] in pixels and schedules a frame flush. */
    fun componentMeasured(id: Int, size: IntSize) {
        sizes[id] = size
        dirtyIds.add(element = id)
        wakeups.trySend(element = Unit)
    }

    /** Waits for measurements, then flushes differing components at the start of the next frame. */
    suspend fun collect(): Nothing {
        while (true) {
            wakeups.receive()
            withFrameNanos { }
            wakeups.tryReceive()
            flush()
        }
    }

    private fun flush() {
        if (dirtyIds.isEmpty()) return
        val ids = dirtyIds.toList()
        dirtyIds.clear()
        val batch = ids.mapNotNull(transform = ::changedMeasurement)
        if (batch.isNotEmpty()) send(revision, batch)
    }

    private fun changedMeasurement(id: Int): Measurement? {
        val node = componentsById[id]
        val size = sizes[id]
        if (node == null || size == null) return null
        return recordIfChanged(node = node, size = size)
    }

    private fun recordIfChanged(node: DocumentNode.Component, size: IntSize): Measurement? {
        val measurement = cappedMeasurement(id = node.id, size = size)
        val previous = lastSent[node.id]
        val changed = if (previous != null) {
            differsFromSent(previous = previous, current = measurement)
        } else {
            differsFromNode(node = node, size = size)
        }
        if (!changed) return null
        lastSent[node.id] = measurement
        return measurement
    }

    private fun cappedMeasurement(id: Int, size: IntSize): Measurement = Measurement(
        id = id,
        width = (size.width / density.density).coerceIn(minimumValue = 0f, maximumValue = MAX_MEASUREMENT_DP),
        height = (size.height / density.density).coerceIn(minimumValue = 0f, maximumValue = MAX_MEASUREMENT_DP),
    )

    private fun differsFromSent(previous: Measurement, current: Measurement): Boolean {
        val sentWidthPx = with(density) { previous.width.dp.roundToPx() }
        val sentHeightPx = with(density) { previous.height.dp.roundToPx() }
        val currentWidthPx = with(density) { current.width.dp.roundToPx() }
        val currentHeightPx = with(density) { current.height.dp.roundToPx() }
        return currentWidthPx != sentWidthPx || currentHeightPx != sentHeightPx
    }

    private fun differsFromNode(node: DocumentNode.Component, size: IntSize): Boolean {
        if (!node.measured) return true
        val nodeWidthPx = with(density) { node.width.dp.roundToPx() }
        val nodeHeightPx = with(density) { node.height.dp.roundToPx() }
        return size.width != nodeWidthPx || size.height != nodeHeightPx
    }

    private fun indexComponents(document: ScreenDocument): Map<Int, DocumentNode.Component> {
        val index = HashMap<Int, DocumentNode.Component>()
        document.root.depthFirst { node -> node.allChildren }.forEach { node ->
            if (node is DocumentNode.Component) index[node.id] = node
        }
        return index
    }
}
