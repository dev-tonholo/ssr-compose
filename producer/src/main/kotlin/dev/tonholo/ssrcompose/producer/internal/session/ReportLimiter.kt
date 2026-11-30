package dev.tonholo.ssrcompose.producer.internal.session

import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.Viewport
import dev.tonholo.ssrcompose.core.message.ConsumerMessage.ComponentMeasured
import dev.tonholo.ssrcompose.core.message.ConsumerMessage.ViewportChanged
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

private val WINDOW = 1.seconds
private const val MERGED_BATCH_COST = 1

private fun Measurement.keepingSlots(names: Set<String>): Measurement = copy(slots = slots.filterKeys { it in names })

internal class ReportLimiter(private val perSecond: Int, private val clock: TimeSource) {
    private var windowStart: TimeMark? = null
    private var passedInWindow = 0
    private var shownSlots = emptyMap<Int, Set<String>>()
    private val held = HashMap<Int, HeldMeasurement>()
    private var heldViewport: Viewport? = null

    fun showing(components: Map<Int, Set<String>>) {
        shownSlots = components
        held.keys.retainAll(components.keys)
        held.replaceAll { id, old ->
            old.copy(measurement = old.measurement.keepingSlots(names = components.getValue(id)))
        }
    }

    fun dropViewport() {
        heldViewport = null
    }

    fun offer(message: ComponentMeasured): List<LimitedReport> =
        passOrMerge(report = LimitedReport.Measured(revision = message.revision, components = message.components)) {
            mergeMeasurements(revision = message.revision, components = message.components)
        }

    fun offer(message: ViewportChanged): List<LimitedReport> =
        passOrMerge(report = LimitedReport.ViewportSet(viewport = message.viewport)) {
            heldViewport = message.viewport
        }

    private fun mergeMeasurements(revision: Long, components: List<Measurement>) {
        components.forEach { reported ->
            shownSlots[reported.id]?.let { names ->
                val kept = reported.keepingSlots(names = names)
                held[reported.id] = HeldMeasurement(revision = revision, measurement = kept)
            }
        }
    }

    private inline fun passOrMerge(report: LimitedReport, merge: () -> Unit): List<LimitedReport> {
        val due = takeDue()
        if (windowStart == null) windowStart = clock.markNow()
        if (passedInWindow < perSecond) {
            passedInWindow++
            return due + report
        }
        merge()
        return due
    }

    fun untilDue(): Duration? {
        val start = windowStart?.takeIf { held.isNotEmpty() || heldViewport != null }
        return start?.let { (WINDOW - it.elapsedNow()).coerceAtLeast(minimumValue = Duration.ZERO) }
    }

    fun takeDue(): List<LimitedReport> {
        val start = windowStart
        if (start != null && start.elapsedNow() < WINDOW) return emptyList()
        val released = release()
        windowStart = if (released.isEmpty()) null else clock.markNow()
        passedInWindow = if (released.isEmpty()) 0 else MERGED_BATCH_COST
        return released
    }

    private fun release(): List<LimitedReport> {
        val viewport = heldViewport?.let { LimitedReport.ViewportSet(viewport = it) }
        dropViewport()
        return listOfNotNull(viewport) + releaseMeasured()
    }

    private fun releaseMeasured(): List<LimitedReport> {
        val released = held.values
            .groupBy(keySelector = { it.revision }, valueTransform = { it.measurement })
            .map { (revision, components) -> LimitedReport.Measured(revision = revision, components = components) }
        held.clear()
        return released
    }

    private data class HeldMeasurement(val revision: Long, val measurement: Measurement)
}
