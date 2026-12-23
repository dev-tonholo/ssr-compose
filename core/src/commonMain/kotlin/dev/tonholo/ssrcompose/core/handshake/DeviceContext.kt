package dev.tonholo.ssrcompose.core.handshake

import kotlinx.serialization.Serializable

private const val MAX_FONT_SCALE = 4f
private const val MAX_DENSITY = 10f
private const val MIN_SCREEN_SIZE_PX = 1
private const val MAX_SCREEN_SIZE_PX = 100_000
private const val MAX_LANGUAGE_LENGTH = 35

/**
 * What the producer may know about the device. It can change during a session.
 * [orientation] is derived from the size. The producer measures text with [fontScale] and lays out in
 * [layoutDirection], turning text sizes into dp with [fontScaleCurve].
 *
 * @throws IllegalArgumentException when [density] is not finite, or [fontScale] is not above 0 or is above 4.
 */
@Serializable
public data class DeviceContext(
    val density: Float,
    val screenWidthPx: Int,
    val screenHeightPx: Int,
    val theme: Theme,
    val language: String,
    val fontScale: Float,
    val fontScaleCurve: FontScaleCurve,
    val layoutDirection: LayoutDirection,
) {
    init {
        require(density.isFinite()) { "A density must be finite, was $density" }
        require(fontScale > 0f && fontScale <= MAX_FONT_SCALE) {
            "A font scale must be above 0 and at most $MAX_FONT_SCALE, was $fontScale"
        }
    }

    val orientation: Orientation
        get() = if (screenWidthPx > screenHeightPx) Orientation.Landscape else Orientation.Portrait

    /** Returns whether density and screen dimensions are within the supported device bounds. */
    public fun isWithinBounds(): Boolean =
        density > 0f && density <= MAX_DENSITY &&
            screenWidthPx in MIN_SCREEN_SIZE_PX..MAX_SCREEN_SIZE_PX &&
            screenHeightPx in MIN_SCREEN_SIZE_PX..MAX_SCREEN_SIZE_PX &&
            language.length <= MAX_LANGUAGE_LENGTH
}
