package dev.tonholo.ssrcompose.producer.internal.session

import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.Viewport
import dev.tonholo.ssrcompose.core.message.ConsumerMessage.ComponentMeasured
import dev.tonholo.ssrcompose.core.message.ConsumerMessage.ViewportChanged
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

private val WINDOW = 1.seconds

internal class ReportLimiter(private val perSecond: Int, private val clock: TimeSource) {
    private var windowStart: TimeMark? = null
    private var passedInWindow = 0
    private val held = HashMap<Int, Measurement>()
    private var heldRevision = 0L
    private var heldViewport: Viewport? = null

    fun offer(message: ComponentMeasured): List<LimitedReport> =
        passOrMerge(report = LimitedReport.Measured(revision = message.revision, components = message.components)) {
            message.components.forEach { held[it.id] = it }
            heldRevision = message.revision
        }

    fun offer(message: ViewportChanged): List<LimitedReport> =
        passOrMerge(report = LimitedReport.ViewportSet(viewport = message.viewport)) {
            heldViewport = message.viewport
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

    fun takeDue(): List<LimitedReport> {
        val start = windowStart
        if (start != null && start.elapsedNow() < WINDOW) return emptyList()
        val released = release()
        windowStart = if (released.isEmpty()) null else clock.markNow()
        passedInWindow = 0
        return released
    }

    private fun release(): List<LimitedReport> = listOfNotNull(releaseViewport(), releaseMeasured())

    private fun releaseViewport(): LimitedReport? =
        heldViewport?.let { LimitedReport.ViewportSet(viewport = it) }.also { heldViewport = null }

    private fun releaseMeasured(): LimitedReport? {
        if (held.isEmpty()) return null
        val released = LimitedReport.Measured(revision = heldRevision, components = held.values.toList())
        held.clear()
        return released
    }
}
