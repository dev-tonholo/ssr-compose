package dev.tonholo.ssrcompose.samples.app.harness

import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.view.FrameMetrics
import android.view.Window

/** Told the times of each frame of the window, from API 26 on, where the platform gives its vsync times. */
internal fun interface VsyncFrameListener {
    fun onFrame(vsyncNanos: Long, intendedVsyncNanos: Long, totalNanos: Long)
}

/** Collects the timing of every frame the window draws, from the platform frame metrics. */
internal class FrameRecorder(private val window: Window, private val vsyncFrames: VsyncFrameListener) {
    private val thread = HandlerThread("frame-recorder").apply { start() }
    private val frames = ArrayList<FrameTiming>()
    private var droppedReports = 0
    private val listener = Window.OnFrameMetricsAvailableListener { _, metrics, dropped ->
        record(metrics = metrics, dropped = dropped)
    }

    fun start() {
        window.addOnFrameMetricsAvailableListener(listener, Handler(thread.looper))
    }

    fun clear() = synchronized(frames) {
        frames.clear()
        droppedReports = 0
    }

    /** How many frame reports the platform dropped since [clear]; those frames have no timing. */
    fun droppedReports(): Int = synchronized(frames) { droppedReports }

    fun statistics(): FrameStatistics = synchronized(frames) { frameStatistics(frames = frames.toList()) }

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
        synchronized(frames) {
            frames += timing
            droppedReports += dropped
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vsyncFrames.onFrame(
                vsyncNanos = metrics.getMetric(FrameMetrics.VSYNC_TIMESTAMP),
                intendedVsyncNanos = metrics.getMetric(FrameMetrics.INTENDED_VSYNC_TIMESTAMP),
                totalNanos = timing.totalNanos,
            )
        }
    }
}
