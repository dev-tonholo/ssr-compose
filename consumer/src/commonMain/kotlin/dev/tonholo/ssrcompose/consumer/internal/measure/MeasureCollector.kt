package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.internal.document.AppliedDocument
import dev.tonholo.ssrcompose.consumer.internal.document.DocumentChanges
import dev.tonholo.ssrcompose.consumer.internal.document.SlotParent
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.MAX_MEASUREMENT_DP
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.document.SlotSpace
import kotlinx.coroutines.channels.Channel

/**
 * Sends the sizes and slot spaces that differ from the document, once per frame.
 */
internal class MeasureCollector(
    private val density: Density,
    private val sources: MeasureSources,
    private val send: (List<Measurement>) -> Unit,
    private val unsettled: UnsettledComponents = UnsettledComponents(),
) {
    private var componentsById: Map<Int, DocumentNode.Component> = emptyMap()
    private var shownRevision: Long? = null
    private var pendingAskedIds: List<Int> = emptyList()
    private var pendingChangedComponentIds: Set<Int> = emptySet()
    private var pendingDrawOrder: Map<Int, Int> = emptyMap()
    private var pendingSlotParents: Map<Int, SlotParent> = emptyMap()
    private var flushPendingOnStart = false
    private val lastSent = HashMap<Int, Measurement>()
    private val queued = LinkedHashSet<Int>()
    private val flushIds = LinkedHashSet<Int>()
    private val shownChanges = Channel<Unit>(capacity = Channel.CONFLATED)

    /** Collects a single pending revision until its tree is detached. */
    constructor(
        applied: AppliedDocument,
        changes: DocumentChanges,
        density: Density,
        sources: MeasureSources,
        send: (List<Measurement>) -> Unit,
        unsettled: UnsettledComponents = UnsettledComponents(),
    ) : this(density = density, sources = sources, send = send, unsettled = unsettled) {
        componentsById = applied.componentsById
        pendingAskedIds = applied.askedIds
        pendingChangedComponentIds = changes.changedComponentIds
        pendingDrawOrder = applied.drawOrder
        pendingSlotParents = applied.slotParents
        flushPendingOnStart = true
    }

    fun show(revision: Long, applied: AppliedDocument, changes: DocumentChanges) {
        if (shownRevision == revision) return
        val firstShow = shownRevision == null
        shownRevision = revision
        componentsById = applied.componentsById
        unsettled.forget(leftIds = changes.leftComponentIds)
        for (id in changes.leftComponentIds) {
            lastSent.remove(key = id)
            queued.remove(element = id)
        }
        if (firstShow) queue(ids = sources.shownMeasuredIds())
        queue(ids = changes.changedComponentIds)
        queue(ids = applied.askedIds)
        queue(ids = unsettled.snapshot())
        if (queued.isNotEmpty()) shownChanges.trySend(element = Unit)
    }

    private fun queue(ids: Collection<Int>) {
        for (id in ids) {
            lastSent.remove(key = id)
            queued.add(element = id)
        }
    }

    /**
     * Flushes at the start of the next frame, then calls [onFirstFlush] with whether the pending document is confirmed.
     * [confirmNow] can decide before that frame, and this call is then cancelled.
     * The first flush waits for [awaitSizes], which suspends while the sizes are not ready to be read.
     * After that it waits for measurements and flushes the differing components at the start of the frame after each.
     */
    suspend fun collect(
        awaitSizes: suspend () -> Unit = {},
        onFirstFlush: suspend (Boolean) -> Unit = {},
    ): Nothing {
        if (flushPendingOnStart) queuePendingFirstFlush()
        withFrameNanos { }
        awaitSizes()
        flushNow()
        onFirstFlush(isConfirmed())
        while (true) {
            sources.awaitChange(shownChanges = shownChanges)
            withFrameNanos { }
            flushNow()
        }
    }

    /** Queues the report and returns true when what is measured confirms the document, else changes nothing. */
    fun confirmNow(): Boolean {
        if (!isConfirmed()) return false
        queuePendingFirstFlush()
        flushNow()
        return true
    }

    private fun isConfirmed(): Boolean {
        if (!flushPendingOnStart) return false
        val toPixels = { dp: Float -> with(density) { dp.dp.roundToPx() } }
        val shownSlotsByComponent = HashMap<Int, Set<String>>()
        return pendingDrawOrder.keys.all { id ->
            isComponentConfirmed(
                id = id,
                shownSlotsByComponent = shownSlotsByComponent,
                toPixels = toPixels,
            )
        }
    }

    private fun isComponentConfirmed(
        id: Int,
        shownSlotsByComponent: MutableMap<Int, Set<String>>,
        toPixels: (Float) -> Int,
    ): Boolean {
        val parent = pendingSlotParents[id]
        if (parent != null && parent.slotName !in shownSlotsByComponent[parent.componentId].orEmpty()) {
            return true
        }
        val node = componentsById[id]
        val measured = node?.let {
            sources.confirmedMeasurementOf(node = it, density = density, toPixels = toPixels)
        }
        return measured != null && run {
            val slots = measured.source.spacesMatching(node = node, density = density)
            if (slots.isNotEmpty()) shownSlotsByComponent[id] = slots.keys
            matchesNode(node = node, size = measured.size, slots = slots, density = density)
        }
    }

    private fun queuePendingFirstFlush() {
        queued.addAll(elements = pendingAskedIds)
        queued.addAll(elements = pendingChangedComponentIds)
        queued.addAll(elements = sources.pendingMeasuredIds())
        queued.addAll(elements = unsettled.snapshot())
    }

    private fun flushNow() {
        shownChanges.tryReceive()
        val changedIds = sources.takeChangedIds()
        if (queued.isEmpty()) {
            flush(ids = changedIds)
        } else {
            flushIds.addAll(elements = queued)
            queued.clear()
            flushIds.addAll(elements = changedIds)
            flush(ids = flushIds)
            flushIds.clear()
        }
    }

    private fun flush(ids: Collection<Int>) {
        if (ids.isEmpty()) return
        sources.observeShown(ids = ids, latest = componentsById, density = density)
        var batch: MutableList<Measurement>? = null
        for (id in ids) {
            val measurement = changedMeasurement(id = id) ?: continue
            if (batch == null) batch = ArrayList()
            batch.add(element = measurement)
        }
        if (batch != null) send(batch)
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
        val matches = matchesNode(node = node, size = measured.size, slots = slots, density = density)
        val differs = !node.measured || !matches
        if (differs) unsettled.add(id = node.id) else unsettled.remove(id = node.id)
        val previous = lastSent[node.id]
        val changed = if (previous != null) {
            differsFromSent(previous = previous, current = measurement, density = density)
        } else {
            differs
        }
        if (!changed) {
            sources.refreshShownBaseline(source = measured.source, measurement = measurement)
            return null
        }
        lastSent[node.id] = measurement
        return measurement
    }
}

private fun matchesNode(
    node: DocumentNode.Component,
    size: IntSize,
    slots: Map<String, Constraints>,
    density: Density,
): Boolean {
    val nodeWidthPx = with(density) { node.width.dp.roundToPx() }
    val nodeHeightPx = with(density) { node.height.dp.roundToPx() }
    return size.width == nodeWidthPx &&
        size.height == nodeHeightPx &&
        !differsInSlotSpaces(nodeSlots = node.slots, actual = slots, density = density)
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
    slots = if (slots.isEmpty()) {
        emptyMap()
    } else {
        slots.mapValues { [_, constraints] -> constraints.toSlotSpace(density = density) }
    },
)

private fun differsFromSent(previous: Measurement, current: Measurement, density: Density): Boolean {
    val sentWidthPx = with(density) { previous.width.dp.roundToPx() }
    val sentHeightPx = with(density) { previous.height.dp.roundToPx() }
    val currentWidthPx = with(density) { current.width.dp.roundToPx() }
    val currentHeightPx = with(density) { current.height.dp.roundToPx() }
    return currentWidthPx != sentWidthPx ||
        currentHeightPx != sentHeightPx ||
        differsInSentSlots(previous = previous.slots, current = current.slots, density = density)
}

private fun differsInSentSlots(
    previous: Map<String, SlotSpace>,
    current: Map<String, SlotSpace>,
    density: Density,
): Boolean {
    if (previous.keys != current.keys) return true
    return current.any { [name, currentSpace] ->
        val previousSpace = previous[name] ?: return@any true
        !currentSpace.matchesInPx(other = previousSpace, density = density)
    }
}

private fun SlotSpace.matchesInPx(other: SlotSpace, density: Density): Boolean =
    minWidth.dpToPx(density = density) == other.minWidth.dpToPx(density = density) &&
        minHeight.dpToPx(density = density) == other.minHeight.dpToPx(density = density) &&
        maxWidth?.dpToPx(density = density) == other.maxWidth?.dpToPx(density = density) &&
        maxHeight?.dpToPx(density = density) == other.maxHeight?.dpToPx(density = density)

private fun Float.dpToPx(density: Density): Int = with(density) { dp.roundToPx() }

private fun differsInSlotSpaces(
    nodeSlots: Map<String, SlotContent>,
    actual: Map<String, Constraints>,
    density: Density,
): Boolean {
    var expectedCount = 0
    for ([name, content] in nodeSlots) {
        val space = content.space ?: continue
        expectedCount++
        val constraints = actual[name]
        if (constraints == null || !constraints.matchesInPx(space = space, density = density)) return true
    }
    return expectedCount != actual.size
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
