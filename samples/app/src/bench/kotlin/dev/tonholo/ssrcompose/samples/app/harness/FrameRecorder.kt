package dev.tonholo.ssrcompose.samples.app.harness

import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.view.FrameMetrics
import android.view.Window

/** Told of each frame the window draws, from API 26 on, where the platform gives the time of its vsync. */
internal fun interface VsyncFrameListener {
    fun onFrame(intendedVsyncNanos: Long, totalNanos: Long, dropped: Int)
}

/** Collects the timing of every frame the window draws, from the platform frame metrics. */
internal class FrameRecorder(
    private val window: Window,
    keepsEach: Boolean,
    private val vsyncFrames: VsyncFrameListener,
) {
    private val thread = HandlerThread("frame-recorder").apply { start() }
    private val log = FrameLog(keepsEach = keepsEach)
    private val listener = Window.OnFrameMetricsAvailableListener { _, metrics, dropped ->
        record(metrics = metrics, dropped = dropped)
    }

    fun start() {
        window.addOnFrameMetricsAvailableListener(listener, Handler(thread.looper))
    }

    fun clear() = synchronized(log) { log.clear() }

    /** How many frame reports the platform dropped since [clear]; those frames have no timing. */
    fun droppedReports(): Int = synchronized(log) { log.droppedReports }

    fun figures(): FrameFigures = synchronized(log) { log.figures() }

    fun stop() {
        window.removeOnFrameMetricsAvailableListener(listener)
        thread.quitSafely()
    }

    private fun record(metrics: FrameMetrics, dropped: Int) {
        val uiNanos = metrics.getMetric(FrameMetrics.INPUT_HANDLING_DURATION) +
            metrics.getMetric(FrameMetrics.ANIMATION_DURATION) +
            metrics.getMetric(FrameMetrics.LAYOUT_MEASURE_DURATION) +
            metrics.getMetric(FrameMetrics.DRAW_DURATION)
        val renderNanos = metrics.getMetric(FrameMetrics.SYNC_DURATION) +
            metrics.getMetric(FrameMetrics.COMMAND_ISSUE_DURATION) +
            metrics.getMetric(FrameMetrics.SWAP_BUFFERS_DURATION)
        val timing = FrameTiming(
            totalNanos = metrics.getMetric(FrameMetrics.TOTAL_DURATION),
            uiNanos = uiNanos,
            renderNanos = renderNanos,
        )
        synchronized(log) { log.add(timing = timing, dropped = dropped) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vsyncFrames.onFrame(
                intendedVsyncNanos = metrics.getMetric(FrameMetrics.INTENDED_VSYNC_TIMESTAMP),
                totalNanos = timing.totalNanos,
                dropped = dropped,
            )
        }
    }
}
