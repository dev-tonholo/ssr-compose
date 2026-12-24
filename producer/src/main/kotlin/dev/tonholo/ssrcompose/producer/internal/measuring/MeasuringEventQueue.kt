package dev.tonholo.ssrcompose.producer.internal.measuring

import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.message.ActionId
import java.util.TreeSet
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.selects.SelectClause1

private const val MAX_QUEUED_MEASUREMENTS = 300_000
private const val MAX_QUEUED_SLOT_SPACES = 300_000
private const val MAX_QUEUED_EVENTS = 64
private const val MAX_FOLDED_REVISIONS = 1_000
private const val MAX_QUEUED_TRIGGERS = 100

/**
 * Thread-safe queue of [MeasuringEvent]s from any caller thread to the scene thread, bounded by measurement and slot
 * space payload as well as total queued events. Consecutive [MeasuringEvent.ContextChanged] events collapse into one,
 * dropping earlier stale reports. When the bound is exceeded while the scene thread is held, reports coalesce per
 * component id while preserving folded revisions and per-id call counts for round counting and observer warnings.
 * It keeps only the latest [MeasuringEvent.Applied], which comes after the other events and survives every collapse
 * and compaction. Triggers and switches wait apart from the events, so no collapse or compaction drops one.
 */
internal class MeasuringEventQueue(
    private val maxMeasurements: Int = MAX_QUEUED_MEASUREMENTS,
    private val maxSlotSpaces: Int = MAX_QUEUED_SLOT_SPACES,
    private val maxEvents: Int = MAX_QUEUED_EVENTS,
    private val maxFoldedRevisions: Int = MAX_FOLDED_REVISIONS,
    private val maxTriggers: Int = MAX_QUEUED_TRIGGERS,
) {
    private data class CoalescedEntry(
        val revision: Long,
        var measurement: Measurement,
        var extraCalls: Int,
    )

    private val lock = Any()
    private val events = ArrayDeque<MeasuringEvent>()
    private var latestApplied: MeasuringEvent.Applied? = null
    private val wake = Channel<Unit>(capacity = Channel.CONFLATED)
    private val triggers = Channel<ActionId>(capacity = maxTriggers)
    private var measurementsCount: Int = 0
    private var slotSpacesCount: Int = 0

    val switches: QueuedSwitches = QueuedSwitches(onQueued = { wake.trySend(Unit) })

    /** Select clause that fires when new events may be waiting. */
    val onWake: SelectClause1<Unit> get() = wake.onReceive

    /** Number of measurements currently queued. */
    val queuedMeasurements: Int get() = synchronized(lock) { measurementsCount }

    /** Number of events currently queued. */
    val queuedEventCount: Int get() = synchronized(lock) { events.size }

    /** Adds [event] and wakes the scene thread, collapsing context changes or compacting if over bound. */
    fun offer(event: MeasuringEvent) {
        synchronized(lock) {
            when (event) {
                MeasuringEvent.ContextChanged -> {
                    events.clear()
                    measurementsCount = 0
                    slotSpacesCount = 0
                    events.addLast(event)
                }
                is MeasuringEvent.Reported -> {
                    events.addLast(event)
                    measurementsCount += event.components.size
                    slotSpacesCount += event.slotSpaces()
                    if (isOverBound) compact()
                }
                is MeasuringEvent.FoldedRevisions -> events.addLast(event)
                is MeasuringEvent.Applied -> latestApplied = event
            }
        }
        wake.trySend(Unit)
    }

    /** Queues a trigger for [action] and wakes the scene thread. False when the queue of triggers is full. */
    fun offerTrigger(action: ActionId): Boolean {
        val queued = triggers.trySend(action).isSuccess
        if (queued) wake.trySend(Unit)
        return queued
    }

    /** Takes the queued triggers in the order they arrived. */
    fun takeTriggers(): List<ActionId> =
        generateSequence { triggers.tryReceive().getOrNull() }.take(n = maxTriggers).toList()

    /** Drains all waiting events in order and clears the payload counts. */
    fun takeAll(): List<MeasuringEvent> {
        wake.tryReceive()
        return synchronized(lock) {
            if (events.isEmpty() && latestApplied == null) return emptyList()
            val drained = events.toList() + listOfNotNull(latestApplied)
            events.clear()
            latestApplied = null
            measurementsCount = 0
            slotSpacesCount = 0
            drained
        }
    }

    private val isOverBound: Boolean
        get() = measurementsCount > maxMeasurements || slotSpacesCount > maxSlotSpaces || events.size > maxEvents

    private fun compact() {
        val lastContextIndex = events.indexOfLast { event -> event is MeasuringEvent.ContextChanged }
        val start = if (lastContextIndex >= 0) lastContextIndex + 1 else 0
        val revisions = collectRevisions(fromIndex = start)
        val coalesced = coalesceReported(fromIndex = start)
        coalesced.forEach { report -> revisions.remove(element = report.revision) }
        val contextSlots = if (lastContextIndex >= 0) 1 else 0
        val maxGroups = (maxEvents - contextSlots - 1).coerceAtLeast(minimumValue = 1)
        val boundedGroups = mergeOverflowGroups(coalesced = coalesced, revisions = revisions, maxGroups = maxGroups)
        revisions.keepLatest(count = maxFoldedRevisions)
        events.clear()
        if (lastContextIndex >= 0) events.addLast(MeasuringEvent.ContextChanged)
        if (revisions.isNotEmpty()) events.addLast(MeasuringEvent.FoldedRevisions(revisions = revisions.toList()))
        boundedGroups.forEach { report -> events.addLast(report) }
        recountPayload()
    }

    private fun mergeOverflowGroups(
        coalesced: List<MeasuringEvent.Reported>,
        revisions: TreeSet<Long>,
        maxGroups: Int,
    ): List<MeasuringEvent.Reported> {
        if (coalesced.size <= maxGroups) return coalesced
        val mergeCount = coalesced.size - maxGroups + 1
        val toMerge = coalesced.subList(fromIndex = 0, toIndex = mergeCount)
        toMerge.dropLast(n = 1).forEach { report -> revisions.add(element = report.revision) }
        val mergedRevisions = HashMap<Int, Long>().apply {
            toMerge.forEach { report ->
                report.components.forEach { measurement ->
                    put(key = measurement.id, value = report.revisionsById[measurement.id] ?: report.revision)
                }
            }
        }
        val merged = MeasuringEvent.Reported(
            revision = toMerge.last().revision,
            components = toMerge.flatMap { report -> report.components },
            extraCallsById = HashMap<Int, Int>().apply {
                toMerge.forEach { report -> putAll(from = report.extraCallsById) }
            },
            revisionsById = mergedRevisions,
        )
        return listOf(merged) + coalesced.subList(fromIndex = mergeCount, toIndex = coalesced.size)
    }

    private fun collectRevisions(fromIndex: Int): TreeSet<Long> {
        val revisions = TreeSet<Long>()
        for (index in fromIndex until events.size) {
            when (val event = events[index]) {
                is MeasuringEvent.Reported -> revisions.add(element = event.revision)
                is MeasuringEvent.FoldedRevisions -> revisions.addAll(elements = event.revisions)
                is MeasuringEvent.Applied,
                MeasuringEvent.ContextChanged,
                -> Unit
            }
        }
        return revisions
    }

    private fun coalesceReported(fromIndex: Int): List<MeasuringEvent.Reported> {
        val latestById = LinkedHashMap<Int, CoalescedEntry>()
        for (index in fromIndex until events.size) {
            val report = events[index] as? MeasuringEvent.Reported ?: continue
            for (measurement in report.components) {
                val originalRevision = report.revisionsById[measurement.id] ?: report.revision
                val priorExtra = report.extraCallsById[measurement.id] ?: 0
                val existing = latestById[measurement.id]
                if (existing == null || originalRevision > existing.revision) {
                    latestById.remove(key = measurement.id)
                    latestById[measurement.id] = CoalescedEntry(
                        revision = originalRevision,
                        measurement = measurement,
                        extraCalls = priorExtra,
                    )
                } else if (originalRevision == existing.revision) {
                    existing.measurement = measurement
                    existing.extraCalls += 1 + priorExtra
                    latestById.remove(key = measurement.id)
                    latestById[measurement.id] = existing
                }
            }
        }
        val bounded = trimToBound(entries = latestById.values.sortedBy { entry -> entry.revision })
        return groupByRevision(entries = bounded)
    }

    private fun trimToBound(entries: List<CoalescedEntry>): List<CoalescedEntry> {
        var totalMeasurements = entries.size
        var totalSlots = entries.sumOf { entry -> entry.measurement.slots.size }
        var dropIndex = 0
        while (dropIndex < entries.size && (totalMeasurements > maxMeasurements || totalSlots > maxSlotSpaces)) {
            totalMeasurements--
            totalSlots -= entries[dropIndex].measurement.slots.size
            dropIndex++
        }
        return if (dropIndex == 0) entries else entries.subList(fromIndex = dropIndex, toIndex = entries.size)
    }

    private fun groupByRevision(entries: Collection<CoalescedEntry>): List<MeasuringEvent.Reported> {
        val componentsByRevision = LinkedHashMap<Long, MutableList<Measurement>>()
        val extrasByRevision = LinkedHashMap<Long, MutableMap<Int, Int>>()
        for (entry in entries) {
            componentsByRevision.getOrPut(key = entry.revision) { mutableListOf() }.add(entry.measurement)
            if (entry.extraCalls > 0) {
                extrasByRevision.getOrPut(key = entry.revision) { HashMap() }[entry.measurement.id] = entry.extraCalls
            }
        }
        return componentsByRevision.map { [revision, components] ->
            MeasuringEvent.Reported(
                revision = revision,
                components = components,
                extraCallsById = extrasByRevision[revision].orEmpty(),
            )
        }
    }

    private fun recountPayload() {
        var measurements = 0
        var slots = 0
        for (event in events) {
            if (event is MeasuringEvent.Reported) {
                measurements += event.components.size
                slots += event.slotSpaces()
            }
        }
        measurementsCount = measurements
        slotSpacesCount = slots
    }
}

private fun MeasuringEvent.Reported.slotSpaces(): Int =
    components.sumOf { measurement -> measurement.slots.size }

private fun TreeSet<Long>.keepLatest(count: Int) {
    while (size > count) {
        pollFirst()
    }
}
