package dev.tonholo.ssrcompose.producer.internal.session

import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.Viewport
import dev.tonholo.ssrcompose.core.handshake.DeviceContext

/** What a [ReportLimiter] lets through, to be applied to the open screen in the order given. */
internal sealed interface LimitedReport {
    /** Sizes the device measured for the document of [revision]. */
    data class Measured(val revision: Long, val components: List<Measurement>) : LimitedReport

    /** The space the app now gives the open screen. */
    data class ViewportSet(val viewport: Viewport) : LimitedReport

    /** The values the app's device now has. */
    data class DeviceSet(val device: DeviceContext) : LimitedReport
}
