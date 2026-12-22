package dev.tonholo.ssrcompose.producer.internal.measuring

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.producer.internal.ScreenFrame
import dev.tonholo.ssrcompose.producer.internal.hole.HoleMeasurement
import dev.tonholo.ssrcompose.producer.internal.hole.toHoleMeasurementOrNull

/**
 * Applies what one hosted screen is told to the components of its [records], and tells [observer] what it had to
 * ignore. Not safe for concurrent use.
 */
internal class ReportApplier(
    private val records: ComponentRecords,
    private val observer: MeasuringObserver,
    private val rounds: MeasuringRounds? = null,
    private val window: SendWindow = SendWindow(),
) {
    data class Application(
        val needsARead: Boolean,
        val shownRevision: Long? = null,
        val correctionRevision: Long? = null,
    )

    private var sent: SentMeasurements? = null
    private val pendingCacheWrites = LinkedHashSet<ComponentRecord>()

    fun sent(frame: ScreenFrame.Sent, measuringContext: Long) {
        window.sent(revision = frame.revision)
        val components = if (records.deepestNesting == 0) emptyMap() else frame.document.root.componentsById()
        sent = SentMeasurements(frame = frame, measuringContext = measuringContext, components = components)
    }

    fun cacheConfirmedMeasurements() {
        if (pendingCacheWrites.isEmpty()) return
        Snapshot.withMutableSnapshot { pendingCacheWrites.forEach { record -> record.cacheConfirmedMeasurement() } }
        pendingCacheWrites.clear()
    }

    /**
     * Takes [events] in order, laying out each component a report measured with its new size and slot spaces, at
     * [density], and opening the window for each acknowledgement. A component read before the measuring context rose to
     * [measuringContext] ignores a report.
     *
     * Reports equal to the frame lay nothing out. Declining to show a pending frame asks the producer to read again.
     */
    fun apply(events: List<MeasuringEvent>, density: Density, measuringContext: Long): Application {
        var eventRead = false
        var acknowledgement = Application(needsARead = false)
        for (event in events) {
            when (event) {
                is MeasuringEvent.Reported -> {
                    eventRead = applyReport(report = event, density = density, measuringContext = measuringContext) ||
                        eventRead
                }
                is MeasuringEvent.FoldedRevisions -> {
                    eventRead = applyFoldedRevisions(revisions = event.revisions) || eventRead
                }
                is MeasuringEvent.Applied -> {
                    val result = applyAcknowledgement(event = event, measuringContext = measuringContext)
                    if (result != null) acknowledgement = result
                }
                MeasuringEvent.ContextChanged -> {
                    rounds?.reset()
                    eventRead = true
                }
            }
        }
        val released = rounds?.releaseIfDue(records = records, measuringContext = measuringContext) == true
        return acknowledgement.copy(needsARead = acknowledgement.needsARead || eventRead || released)
    }

    private fun applyAcknowledgement(event: MeasuringEvent.Applied, measuringContext: Long): Application? {
        window.applied(revision = event.revision)
        val latest = sent ?: return null
        return when {
            event.revision != latest.frame.revision || latest.shown != null -> null
            latest.measuringContext != measuringContext -> null
            !latest.frame.pending -> {
                latest.shown = event.shown
                if (event.shown) rounds?.onFrameShown()
                null
            }
            event.shown && latest.unconfirmed.isEmpty() -> {
                latest.shown = true
                rounds?.onFrameShown()
                Application(needsARead = false, shownRevision = event.revision)
            }
            else -> {
                latest.shown = false
                Application(needsARead = true, correctionRevision = event.revision.takeIf { event.shown })
            }
        }
    }

    private fun applyFoldedRevisions(revisions: List<Long>): Boolean {
        if (rounds == null) return false
        var reachedLimit = false
        if (rounds.isHolding) {
            rounds.touchHold()
        } else {
            val wasPending = records.pending(holding = false)
            val allHadReport = records.allHaveReport
            for (revision in revisions) {
                if (rounds.isHolding) break
                val reached = rounds.countRoundIfEligible(
                    revision = revision,
                    wasPending = wasPending,
                    allHadReport = allHadReport,
                    deepestNesting = records.deepestNesting,
                )
                if (reached) {
                    reachedLimit = true
                }
            }
        }
        return reachedLimit
    }

    private fun applyReport(report: MeasuringEvent.Reported, density: Density, measuringContext: Long): Boolean {
        val wasHolding = rounds?.isHolding == true
        val wasPending = records.pending(holding = false)
        val allHadReport = records.allHaveReport
        if (wasHolding) rounds.touchHold()
        val tooLargeIds = HashSet<Int>()
        val unknownIds = HashSet<Int>()
        val outcomes = Snapshot.withMutableSnapshot {
            report.components.mapTo(destination = HashSet()) { measurement ->
                val measurementRevision = report.revisionsById[measurement.id] ?: report.revision
                val outcome = applyOne(
                    report = Report(measurement = measurement, revision = measurementRevision),
                    density = density,
                    measuringContext = measuringContext,
                    holding = wasHolding,
                )
                if (outcome == MeasurementOutcome.MeasurementTooLarge) tooLargeIds.add(element = measurement.id)
                if (outcome == MeasurementOutcome.UnknownComponent && measurementRevision == records.latestRevision) {
                    unknownIds.add(element = measurement.id)
                }
                outcome
            }
        }
        notifyObservers(report = report, outcomes = outcomes, tooLargeIds = tooLargeIds, unknownIds = unknownIds)
        val hasComponentOutcome =
            MeasurementOutcome.Applied in outcomes || MeasurementOutcome.Stale in outcomes
        val reachedLimit = if (!wasHolding && rounds != null && hasComponentOutcome) {
            rounds.countRoundIfEligible(
                revision = report.revision,
                wasPending = wasPending,
                allHadReport = allHadReport,
                deepestNesting = records.deepestNesting,
            )
        } else {
            false
        }
        val confirmedAfterDecline = sent?.pendingShowDeclined == true && MeasurementOutcome.Confirmed in outcomes
        return MeasurementOutcome.Applied in outcomes || reachedLimit || confirmedAfterDecline
    }

    private fun notifyObservers(
        report: MeasuringEvent.Reported,
        outcomes: Set<MeasurementOutcome>,
        tooLargeIds: Set<Int>,
        unknownIds: Set<Int>,
    ) {
        if (MeasurementOutcome.MeasurementTooLarge in outcomes) {
            val extra = maxExtraCalls(extraCallsById = report.extraCallsById, ids = tooLargeIds)
            repeat(times = 1 + extra) { observer.onMeasurementTooLarge() }
        }
        if (unknownIds.isNotEmpty()) {
            val extra = maxExtraCalls(extraCallsById = report.extraCallsById, ids = unknownIds)
            repeat(times = 1 + extra) { observer.onUnknownComponent() }
        }
    }

    private fun maxExtraCalls(extraCallsById: Map<Int, Int>, ids: Set<Int>): Int =
        if (extraCallsById.isEmpty()) 0 else ids.maxOfOrNull { id -> extraCallsById[id] ?: 0 } ?: 0

    private fun applyOne(
        report: Report,
        density: Density,
        measuringContext: Long,
        holding: Boolean,
    ): MeasurementOutcome {
        (val measurement, val revision) = report
        val id = measurement.id
        val record = records[id]
        val latest = sent?.takeIf { it.frame.revision == revision }
        val node = latest?.components?.get(key = id)
        val inPixels = measurement.toHoleMeasurementOrNull(density = density)
        val matchesFrame = inPixels != null && node?.matches(measurement = inPixels, density = density) == true
        val outcome = when {
            inPixels == null -> MeasurementOutcome.MeasurementTooLarge
            record == null -> MeasurementOutcome.UnknownComponent
            holding && record.hasUsableReport -> {
                rounds?.hold(
                    id = id,
                    revision = revision,
                    measurement = measurement,
                    givenSlots = record.input.slots.keys,
                )
                MeasurementOutcome.Held
            }
            else -> record.report(
                revision = revision, measuringContext = measuringContext, measurement = measurement,
                matchesFrame = matchesFrame,
            )
        }
        if (node != null && latest.frame.pending && latest.shown == null) {
            if (outcome == MeasurementOutcome.Confirmed) latest.unconfirmed.remove(element = id)
            else latest.unconfirmed.add(element = id)
        }
        if (outcome == MeasurementOutcome.Confirmed && record != null) pendingCacheWrites.add(element = record)
        return outcome
    }

    private data class Report(val measurement: Measurement, val revision: Long)

    private class SentMeasurements(
        val frame: ScreenFrame.Sent,
        val measuringContext: Long,
        val components: Map<Int, DocumentNode.Component>,
    ) {
        val unconfirmed = components.values.filterNot { node -> node.measured }.mapTo(HashSet()) { node -> node.id }
        var shown: Boolean? = null
        val pendingShowDeclined: Boolean get() = frame.pending && shown == false
    }
}

private fun DocumentNode.componentsById(): Map<Int, DocumentNode.Component> = buildMap {
    val remaining = ArrayDeque<DocumentNode>()
    remaining.addLast(element = this@componentsById)
    while (remaining.isNotEmpty()) {
        when (val node = remaining.removeLast()) {
            is DocumentNode.Box -> remaining.addAll(elements = node.children)
            is DocumentNode.Scroll -> remaining.addAll(elements = node.children)
            is DocumentNode.Switcher -> node.variants.forEach { remaining.addAll(elements = it) }
            is DocumentNode.Component -> {
                put(key = node.id, value = node)
                node.slots.values.forEach { remaining.addAll(elements = it.nodes) }
            }
            is DocumentNode.Text -> Unit
        }
    }
}

private fun DocumentNode.Component.matches(measurement: HoleMeasurement, density: Density): Boolean = with(density) {
    measurement.size.width == width.dp.roundToPx() && measurement.size.height == height.dp.roundToPx() &&
        measurement.slots.size == slots.values.count { slot -> slot.space != null } &&
        measurement.slots.all { [name, constraints] ->
            slots[name]?.space?.matches(constraints = constraints, density = density) == true
        }
}

private fun SlotSpace.matches(constraints: Constraints, density: Density): Boolean = with(density) {
    minWidth.dp.roundToPx() == constraints.minWidth && minHeight.dp.roundToPx() == constraints.minHeight &&
        (maxWidth?.dp?.roundToPx() ?: Constraints.Infinity) == constraints.maxWidth &&
        (maxHeight?.dp?.roundToPx() ?: Constraints.Infinity) == constraints.maxHeight
}
