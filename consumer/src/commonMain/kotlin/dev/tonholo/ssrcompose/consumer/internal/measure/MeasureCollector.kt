package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.internal.document.allChildren
import dev.tonholo.ssrcompose.consumer.internal.document.depthFirst
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.MAX_MEASUREMENT_DP
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.SlotSpace

/**
 * Sends the sizes and slot spaces that differ from the document, once per frame.
 */
internal class MeasureCollector(
    document: ScreenDocument,
    private val density: Density,
    private val sources: MeasureSources,
    private val send: (List<Measurement>) -> Unit,
) {
    private val componentsById: Map<Int, DocumentNode.Component> = indexComponents(document = document)
    private val lastSent = HashMap<Int, Measurement>()

    /**
     * Flushes at the start of the next frame, then calls [onFirstFlush] whatever it flushed.
     * After that it waits for measurements and flushes the differing components at the start of the frame after each.
     */
    suspend fun collect(onFirstFlush: () -> Unit = {}): Nothing {
        flushOnNextFrame(replayIds = replayableIds())
        onFirstFlush()
        while (true) {
            sources.awaitChange()
            flushOnNextFrame(replayIds = emptyList())
        }
    }

    private fun replayableIds(): List<Int> = sources.replayIds().filter { id ->
        val node = componentsById[id]
        node != null && sources.measurementOf(node = node, density = density.density) != null
    }

    private suspend fun flushOnNextFrame(replayIds: List<Int>) {
        withFrameNanos { }
        val changedIds = sources.takeChangedIds()
        flush(ids = if (replayIds.isEmpty()) changedIds else replayIds.union(other = changedIds))
    }

    private fun flush(ids: Collection<Int>) {
        if (ids.isEmpty()) return
        sources.observeShown(ids = ids, latest = componentsById, density = density)
        val batch = ids.mapNotNull(transform = ::changedMeasurement)
        if (batch.isNotEmpty()) send(batch)
    }

    private fun changedMeasurement(id: Int): Measurement? {
        val node = componentsById[id]
        val measured = node?.let { sources.measurementOf(node = it, density = density.density) } ?: return null
        val slots = measured.source.spacesMatching(node = measured.slotReference, density = density)
        return recordIfChanged(node = node, measured = measured, slots = slots)
    }

    private fun recordIfChanged(
        node: DocumentNode.Component,
        measured: MeasureSources.MeasuredNode,
        slots: Map<String, Constraints>,
    ): Measurement? {
        val measurement = cappedMeasurement(node = node, size = measured.size, slots = slots, density = density)
        val previous = lastSent[node.id]
        val changed = if (previous != null) {
            differsFromSent(previous = previous, current = measurement)
        } else {
            differsFromNode(node = node, size = measured.size, slots = slots)
        }
        if (!changed) {
            sources.refreshShownBaseline(source = measured.source, measurement = measurement)
            return null
        }
        lastSent[node.id] = measurement
        return measurement
    }

    private fun differsFromSent(previous: Measurement, current: Measurement): Boolean {
        val sentWidthPx = with(density) { previous.width.dp.roundToPx() }
        val sentHeightPx = with(density) { previous.height.dp.roundToPx() }
        val currentWidthPx = with(density) { current.width.dp.roundToPx() }
        val currentHeightPx = with(density) { current.height.dp.roundToPx() }
        return currentWidthPx != sentWidthPx ||
            currentHeightPx != sentHeightPx ||
            differsInSentSlots(previous = previous.slots, current = current.slots, density = density)
    }

    private fun differsFromNode(
        node: DocumentNode.Component,
        size: IntSize,
        slots: Map<String, Constraints>,
    ): Boolean {
        val nodeWidthPx = with(density) { node.width.dp.roundToPx() }
        val nodeHeightPx = with(density) { node.height.dp.roundToPx() }
        val nodeSpaces = node.slots
            .mapNotNull { (name, content) -> content.space?.let { space -> name to space } }
            .toMap()
        return !node.measured ||
            size.width != nodeWidthPx ||
            size.height != nodeHeightPx ||
            differsInSlotSpaces(expected = nodeSpaces, actual = slots, density = density)
    }

    private fun indexComponents(document: ScreenDocument): Map<Int, DocumentNode.Component> {
        val index = HashMap<Int, DocumentNode.Component>()
        document.root.depthFirst { node -> node.allChildren }.forEach { node ->
            if (node is DocumentNode.Component) index[node.id] = node
        }
        return index
    }
}

internal fun MeasuredSizes.spacesMatching(node: DocumentNode.Component, density: Density) =
    spacesOf(componentId = node.id) { slot, constraints ->
        val documentSpace = node.slots[slot]?.space
        documentSpace != null && constraints.matchesInPx(space = documentSpace, density = density)
    }

internal fun cappedMeasurement(
    node: DocumentNode.Component,
    size: IntSize,
    slots: Map<String, Constraints>,
    density: Density,
) = Measurement(
    id = node.id,
    width = size.width.pxToBoundedDp(density = density),
    height = size.height.pxToBoundedDp(density = density),
    slots = slots.mapValues { (_, constraints) -> constraints.toSlotSpace(density = density) },
)

private fun differsInSentSlots(
    previous: Map<String, SlotSpace>,
    current: Map<String, SlotSpace>,
    density: Density,
): Boolean {
    if (previous.keys != current.keys) return true
    return current.any { (name, currentSpace) ->
        val previousSpace = previous[name] ?: return@any true
        !currentSpace.matchesInPx(other = previousSpace, density = density)
    }
}

private fun SlotSpace.matchesInPx(other: SlotSpace, density: Density): Boolean =
    minWidth.dpToPx(density = density) == other.minWidth.dpToPx(density = density) &&
        minHeight.dpToPx(density = density) == other.minHeight.dpToPx(density = density) &&
        maxWidth.dpToPxOrNull(density = density) == other.maxWidth.dpToPxOrNull(density = density) &&
        maxHeight.dpToPxOrNull(density = density) == other.maxHeight.dpToPxOrNull(density = density)

private fun Float.dpToPx(density: Density): Int = with(density) { dp.roundToPx() }

private fun Float?.dpToPxOrNull(density: Density): Int? = this?.dpToPx(density = density)

private fun differsInSlotSpaces(
    expected: Map<String, SlotSpace>,
    actual: Map<String, Constraints>,
    density: Density,
): Boolean {
    if (actual.keys != expected.keys) return true
    return actual.any { (name, constraints) ->
        val space = expected[name] ?: return@any true
        !constraints.matchesInPx(space = space, density = density)
    }
}

internal fun Constraints.matchesInPx(space: SlotSpace, density: Density): Boolean {
    val minWidthPx = with(density) { space.minWidth.dp.roundToPx() }
    val minHeightPx = with(density) { space.minHeight.dp.roundToPx() }
    val maxWidthPx = space.maxWidth?.let { max -> with(density) { max.dp.roundToPx() } } ?: Constraints.Infinity
    val maxHeightPx = space.maxHeight?.let { max -> with(density) { max.dp.roundToPx() } } ?: Constraints.Infinity
    return minWidth == minWidthPx &&
        maxWidth == maxWidthPx &&
        minHeight == minHeightPx &&
        maxHeight == maxHeightPx
}

private fun Constraints.toSlotSpace(density: Density): SlotSpace = SlotSpace(
    minWidth = minWidth.pxToBoundedDp(density = density),
    maxWidth = if (hasBoundedWidth) maxWidth.pxToBoundedDp(density = density) else null,
    minHeight = minHeight.pxToBoundedDp(density = density),
    maxHeight = if (hasBoundedHeight) maxHeight.pxToBoundedDp(density = density) else null,
)

private fun Int.pxToBoundedDp(density: Density): Float =
    (this / density.density).coerceIn(minimumValue = 0f, maximumValue = MAX_MEASUREMENT_DP)
