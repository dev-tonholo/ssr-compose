package dev.tonholo.ssrcompose.samples.app.harness

import kotlin.math.ceil

private const val NANOS_PER_MILLI = 1_000_000.0
private const val ONE_FRAME_NANOS = 16_700_000L
private const val TWO_FRAMES_NANOS = 33_000_000L
private const val MEDIAN = 0.50
private const val NINETY_FIFTH = 0.95

/** How long one frame took, in total and split into the part on the UI thread and the part on the render thread. */
internal data class FrameTiming(val totalNanos: Long, val uiNanos: Long, val renderNanos: Long)

internal data class FrameStatistics(
    val frames: Int,
    val overOneFrame: Int,
    val overTwoFrames: Int,
    val totalP50Millis: Double,
    val totalP95Millis: Double,
    val totalMaxMillis: Double,
    val uiP50Millis: Double,
    val uiP95Millis: Double,
    val renderP50Millis: Double,
    val renderP95Millis: Double,
)

internal fun frameStatistics(frames: List<FrameTiming>): FrameStatistics {
    val totals = frames.map { it.totalNanos }.sorted()
    val ui = frames.map { it.uiNanos }.sorted()
    val render = frames.map { it.renderNanos }.sorted()
    return FrameStatistics(
        frames = frames.size,
        overOneFrame = totals.count { it > ONE_FRAME_NANOS },
        overTwoFrames = totals.count { it > TWO_FRAMES_NANOS },
        totalP50Millis = totals.percentileMillis(fraction = MEDIAN),
        totalP95Millis = totals.percentileMillis(fraction = NINETY_FIFTH),
        totalMaxMillis = totals.lastOrNull()?.toMillis() ?: 0.0,
        uiP50Millis = ui.percentileMillis(fraction = MEDIAN),
        uiP95Millis = ui.percentileMillis(fraction = NINETY_FIFTH),
        renderP50Millis = render.percentileMillis(fraction = MEDIAN),
        renderP95Millis = render.percentileMillis(fraction = NINETY_FIFTH),
    )
}

internal fun List<Double>.median(): Double = sorted().percentile(fraction = MEDIAN)

internal fun List<Double>.p95(): Double = sorted().percentile(fraction = NINETY_FIFTH)

private fun List<Long>.percentileMillis(fraction: Double): Double =
    if (isEmpty()) 0.0 else this[nearestRank(fraction = fraction)].toMillis()

private fun List<Double>.percentile(fraction: Double): Double =
    if (isEmpty()) 0.0 else this[nearestRank(fraction = fraction)]

private fun List<*>.nearestRank(fraction: Double): Int =
    ceil(fraction * size).toInt().coerceAtLeast(minimumValue = 1) - 1

private fun Long.toMillis() = this / NANOS_PER_MILLI
