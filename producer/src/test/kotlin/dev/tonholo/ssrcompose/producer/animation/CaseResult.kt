package dev.tonholo.ssrcompose.producer.animation

import java.util.Locale
import kotlin.time.Duration
import kotlin.time.DurationUnit

internal const val TABLE_HEADER =
    "ANIMATION | run | kind | A | ack ms | renders/s per screen mean/min/max | longest gap ms | documents/s | " +
        "write to document ms med/p95/max (n) | first screen ms med/p95/max (n) | scene busy % | gc %"

/**
 * What one case measured in [length].
 *
 * @property documents how many documents all the animating screens sent.
 */
internal data class CaseResult(
    val case: AnimationCase,
    val length: Duration,
    val frames: List<ScreenFrames>,
    val documents: Int,
    val writes: Latencies,
    val firstScreens: Latencies,
    val busy: Duration,
    val collecting: Duration,
) {
    /**
     * Whether the animating screens rendered and sent what their kind says. While a device waits before it
     * acknowledges, a window can fall between two documents and hold neither a frame nor a document.
     */
    val isPlausible: Boolean
        get() {
            val rendered = frames.sumOf { it.count } > 0
            return when {
                case.screens == 0 -> true
                case.kind == AnimationKind.Unchanged -> rendered && documents == 0
                else -> case.ackDelay > Duration.ZERO || (rendered && documents > 0)
            }
        }

    fun row(run: Int): String = listOf(
        "ANIMATION",
        run,
        if (case.screens == 0) "none" else case.kind.label,
        case.screens,
        case.ackDelay.inWholeMilliseconds,
        renders(),
        frames.maxOfOrNull { it.longestGap }?.inWholeMilliseconds ?: "-",
        perSecond(count = documents.toDouble()),
        writes,
        firstScreens,
        percent(part = busy),
        percent(part = collecting),
    ).joinToString(separator = " | ")

    private fun renders(): String {
        if (frames.isEmpty()) return "-"
        val counts = frames.map { it.count }
        return listOf(counts.average(), counts.min().toDouble(), counts.max().toDouble())
            .joinToString(separator = "/") { perSecond(count = it) }
    }

    private fun perSecond(count: Double): String =
        String.format(Locale.ROOT, "%.1f", count / length.toDouble(unit = DurationUnit.SECONDS))

    private fun percent(part: Duration): String = String.format(Locale.ROOT, "%.0f", 100 * (part / length))
}
