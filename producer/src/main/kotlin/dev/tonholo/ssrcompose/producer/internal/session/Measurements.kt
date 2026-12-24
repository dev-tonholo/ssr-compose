package dev.tonholo.ssrcompose.producer.internal.session

import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.producer.ProducerEvent
import dev.tonholo.ssrcompose.producer.ProducerLimits
import dev.tonholo.ssrcompose.producer.internal.ScreenFrame
import dev.tonholo.ssrcompose.producer.internal.measuring.MeasuringObserver
import kotlin.time.TimeSource
import kotlinx.coroutines.flow.MutableSharedFlow

/** Routes measurement reports, viewport and device changes, and owns the rate budget of one conversation. */
internal class Measurements(perSecond: Int, clock: TimeSource, private val deviceChanges: DeviceChanges) {
    private val limiter = ReportLimiter(perSecond = perSecond, clock = clock)
    private var latestRevision: Long? = null
    private var revisionAwaitingAcknowledgement: Long? = null

    fun sending(frame: ScreenFrame.Sent) {
        limiter.showing(components = componentSlots(root = frame.document.root))
        latestRevision = frame.revision
        revisionAwaitingAcknowledgement = frame.revision
    }

    fun openingScreen() {
        limiter.dropViewport()
        clearScreen()
    }

    fun clearScreen() {
        limiter.showing(components = emptyMap())
        revisionAwaitingAcknowledgement = null
    }

    fun receive(screen: OpenedScreen?, message: ConsumerMessage.ComponentMeasured) {
        val sentRevision = latestRevision ?: return
        if (message.revision > sentRevision) return
        apply(screen = screen, reports = limiter.offer(message = message))
    }

    fun receive(screen: OpenedScreen?, message: ConsumerMessage.ViewportChanged) {
        if (screen == null) return
        apply(screen = screen, reports = limiter.offer(message = message))
    }

    fun receive(screen: OpenedScreen?, message: ConsumerMessage.DeviceChanged) {
        if (!deviceChanges.admits(screen = screen?.name, device = message.device)) return
        apply(screen = screen, reports = limiter.offer(message = message))
    }

    /** Whether [message] names the revision that waits, also when no screen is left to take it. */
    fun applied(screen: AcknowledgementTarget?, message: ConsumerMessage.ScreenApplied): Boolean {
        if (!awaits(revision = message.revision)) return false
        revisionAwaitingAcknowledgement = null
        screen?.applied(message = message)
        return true
    }

    fun awaits(revision: Long): Boolean = revision == revisionAwaitingAcknowledgement

    fun untilDue() = limiter.untilDue()

    fun applyDue(screen: OpenedScreen?) {
        apply(screen = screen, reports = limiter.takeDue())
    }

    private fun apply(screen: OpenedScreen?, reports: List<LimitedReport>) {
        reports.forEach { report ->
            when (report) {
                is LimitedReport.Measured -> screen?.measured(report = report)
                is LimitedReport.ViewportSet -> screen?.resize(report = report)
                is LimitedReport.DeviceSet -> deviceChanges.apply(screen = screen, device = report.device)
            }
        }
    }
}

private fun componentSlots(root: DocumentNode.Box): Map<Int, Set<String>> = buildMap {
    val remaining = ArrayDeque<DocumentNode>()
    remaining.addLast(element = root)
    while (remaining.isNotEmpty()) {
        when (val node = remaining.removeLast()) {
            is DocumentNode.Box -> remaining.addAll(elements = node.children)
            is DocumentNode.Scroll -> remaining.addAll(elements = node.children)
            is DocumentNode.Switcher -> node.variants.forEach { remaining.addAll(elements = it) }
            is DocumentNode.Component -> {
                put(key = node.id, value = node.slots.keys)
                node.slots.values.forEach { remaining.addAll(elements = it.nodes) }
            }
            is DocumentNode.Text -> Unit
        }
    }
}

/** Settings and event reporting for the measuring loop of each open screen. */
internal class ScreenMeasuring(limits: ProducerLimits, private val events: MutableSharedFlow<ProducerEvent>) {
    val extraRounds = limits.measuringRounds

    fun observer(screen: String): MeasuringObserver = object : MeasuringObserver {
        override fun onUnknownComponent() {
            refuse(reason = "a measurement for an unknown component")
        }

        override fun onMeasurementTooLarge() {
            refuse(reason = "a measurement too large for the layout")
        }

        override fun onLayoutNotSettled() {
            events.tryEmit(ProducerEvent.LayoutNotSettled(screen = screen))
        }

        private fun refuse(reason: String) {
            events.tryEmit(ProducerEvent.MessageRefused(screen = screen, reason = reason))
        }
    }
}
