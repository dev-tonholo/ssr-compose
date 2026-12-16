@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.shownFrame
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent

internal const val RECORDED_REVISION = 4L

internal data class ReportedBatch(val revision: Long, val components: List<Measurement>)

/** A collecting [MeasureCollector] over [nodes] and [sizes], with the batches it sends. */
internal class RecordingCollector(
    private val scope: TestScope,
    nodes: List<DocumentNode.Component>,
    private val density: Float,
    val sizes: MeasuredSizes = MeasuredSizes(),
    onReport: (ReportedBatch) -> Unit = {},
) {
    private val clock = BroadcastFrameClock()
    private var frameTimeNanos = 0L
    private var shown = shownFrame(
        revision = RECORDED_REVISION,
        document = documentOf(*nodes.toTypedArray()),
        density = density,
    )
    val batches = mutableListOf<ReportedBatch>()

    /** For each call of the first flush callback, how many batches had been sent by then. */
    val batchesAtFirstFlush = mutableListOf<Int>()
    val collector = MeasureCollector(
        density = Density(density = density),
        sources = MeasureSources(shown = sizes),
        send = { measured ->
            val batch = ReportedBatch(revision = shown.revision, components = measured)
            batches += batch
            onReport(batch)
        },
    )
    val isAwaitingFrame: Boolean get() = clock.hasAwaiters

    init {
        collector.show(revision = shown.revision, applied = shown.applied, changes = shown.changes)
        scope.backgroundScope.launch(context = clock) {
            collector.collect(onFirstFlush = { batchesAtFirstFlush += batches.size })
        }
        scope.runCurrent()
    }

    fun show(revision: Long, vararg nodes: DocumentNode.Component) {
        shown = shownFrame(
            revision = revision,
            document = documentOf(*nodes),
            held = shown.applied,
            density = density,
        )
        collector.show(revision = revision, applied = shown.applied, changes = shown.changes)
    }

    /** Runs the next frame, in which the collector sends what was measured before it. */
    fun sendFrame() {
        scope.runCurrent()
        clock.sendFrame(timeNanos = frameTimeNanos++)
        scope.runCurrent()
    }

    fun componentMeasured(id: Int, size: IntSize) {
        val node = shown.applied.componentsById.getValue(key = id)
        sizes.componentMeasured(node = node, size = size, density = density)
    }

    operator fun component1(): MeasuredSizes = sizes

    operator fun component2(): List<ReportedBatch> = batches
}
