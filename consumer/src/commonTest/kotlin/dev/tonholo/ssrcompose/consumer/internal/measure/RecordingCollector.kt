@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import dev.tonholo.ssrcompose.consumer.testing.documentOf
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
    private val nodes: List<DocumentNode.Component>,
    private val density: Float,
    val sizes: MeasuredSizes = MeasuredSizes(),
) {
    private val clock = BroadcastFrameClock()
    private var frameTimeNanos = 0L
    val batches = mutableListOf<ReportedBatch>()

    /** For each call of the first flush callback, how many batches had been sent by then. */
    val batchesAtFirstFlush = mutableListOf<Int>()
    val collector = MeasureCollector(
        document = documentOf(*nodes.toTypedArray()),
        density = Density(density = density),
        sources = MeasureSources(shown = sizes),
        send = { measured -> batches += ReportedBatch(revision = RECORDED_REVISION, components = measured) },
    )
    val isAwaitingFrame: Boolean get() = clock.hasAwaiters

    init {
        scope.backgroundScope.launch(context = clock) {
            collector.collect(onFirstFlush = { batchesAtFirstFlush += batches.size })
        }
        scope.runCurrent()
    }

    /** Runs the next frame, in which the collector sends what was measured before it. */
    fun sendFrame() {
        scope.runCurrent()
        clock.sendFrame(timeNanos = frameTimeNanos++)
        scope.runCurrent()
    }

    fun componentMeasured(id: Int, size: IntSize) {
        val node = nodes.single { it.id == id }
        sizes.componentMeasured(node = node, size = size, density = density)
    }

    operator fun component1(): MeasuredSizes = sizes

    operator fun component2(): List<ReportedBatch> = batches
}
