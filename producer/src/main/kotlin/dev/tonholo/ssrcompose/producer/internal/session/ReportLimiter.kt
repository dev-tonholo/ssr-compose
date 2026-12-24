package dev.tonholo.ssrcompose.producer.internal.session

import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.Viewport
import dev.tonholo.ssrcompose.core.handshake.DeviceContext
import dev.tonholo.ssrcompose.core.message.ConsumerMessage.ComponentMeasured
import dev.tonholo.ssrcompose.core.message.ConsumerMessage.DeviceChanged
import dev.tonholo.ssrcompose.core.message.ConsumerMessage.ViewportChanged
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

private val WINDOW = 1.seconds
private const val MERGED_BATCH_COST = 1

private fun Measurement.keepingSlots(names: Set<String>): Measurement = copy(slots = slots.filterKeys { it in names })

/**
 * Lets at most [perSecond] measurement, viewport and device messages of a session through in each window of one
 * second. What arrives over the limit is merged, keeping the latest device, the latest viewport and the latest
 * measurement of each shown component with the revision it named and only its shown slots. The merged reports are due
 * when the next window starts, and together they count as one message of that window. Each merged component is in
 * one of them, so the order between the merged revisions carries no meaning.
 *
 * Not safe for concurrent use: the caller makes one call at a time.
 */
internal class ReportLimiter(private val perSecond: Int, private val clock: TimeSource) {
    private var windowStart: TimeMark? = null
    private var passedInWindow = 0
    private var shownSlots = emptyMap<Int, Set<String>>()
    private val held = HashMap<Int, HeldMeasurement>()
    private var heldViewport: Viewport? = null
    private var heldDevice: DeviceContext? = null

    /**
     * Call before sending each frame, with the ids of its [components], each with the names of the slots the frame
     * gives it. Only these components and slot spaces are merged; before the first call, none is. [components] and
     * its sets must not change afterwards.
     */
    fun showing(components: Map<Int, Set<String>>) {
        shownSlots = components
        held.keys.retainAll(components.keys)
        held.replaceAll { id, old ->
            old.copy(measurement = old.measurement.keepingSlots(names = components.getValue(id)))
        }
    }

    /**
     * Forgets the merged viewport, for when a newer one reaches the screen without passing through this limiter.
     * The window and its count stay.
     */
    fun dropViewport() {
        heldViewport = null
    }

    /** What to apply now, in order: any merged reports that are due, then [message] if it is within the limit. */
    fun offer(message: ComponentMeasured): List<LimitedReport> =
        passOrMerge(report = LimitedReport.Measured(revision = message.revision, components = message.components)) {
            mergeMeasurements(revision = message.revision, components = message.components)
        }

    /** What to apply now, in order: any merged reports that are due, then [message] if it is within the limit. */
    fun offer(message: ViewportChanged): List<LimitedReport> =
        passOrMerge(report = LimitedReport.ViewportSet(viewport = message.viewport)) {
            heldViewport = message.viewport
        }

    /** What to apply now, in order: any merged reports that are due, then [message] if it is within the limit. */
    fun offer(message: DeviceChanged): List<LimitedReport> =
        passOrMerge(report = LimitedReport.DeviceSet(device = message.device)) {
            heldDevice = message.device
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

    /** The time left until [takeDue] gives out the merged reports, or null when there is none. */
    fun untilDue(): Duration? {
        val start = windowStart?.takeIf { held.isNotEmpty() || heldViewport != null || heldDevice != null }
        return start?.let { (WINDOW - it.elapsedNow()).coerceAtLeast(minimumValue = Duration.ZERO) }
    }

    /** The merged reports whose window has started, each given out once; empty when none is due. */
    fun takeDue(): List<LimitedReport> {
        val start = windowStart
        if (start != null && start.elapsedNow() < WINDOW) return emptyList()
        val released = release()
        windowStart = if (released.isEmpty()) null else clock.markNow()
        passedInWindow = if (released.isEmpty()) 0 else MERGED_BATCH_COST
        return released
    }

    private fun release(): List<LimitedReport> {
        val device = heldDevice?.let { LimitedReport.DeviceSet(device = it) }
        val viewport = heldViewport?.let { LimitedReport.ViewportSet(viewport = it) }
        heldDevice = null
        dropViewport()
        return listOfNotNull(device, viewport) + releaseMeasured()
    }

    private fun releaseMeasured(): List<LimitedReport> {
        val released = held.values
            .groupBy(keySelector = { it.revision }, valueTransform = { it.measurement })
            .map { [revision, components] -> LimitedReport.Measured(revision = revision, components = components) }
        held.clear()
        return released
    }

    private data class HeldMeasurement(val revision: Long, val measurement: Measurement)
}
