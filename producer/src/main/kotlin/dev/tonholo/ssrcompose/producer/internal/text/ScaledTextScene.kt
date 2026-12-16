package dev.tonholo.ssrcompose.producer.internal.text

import dev.tonholo.ssrcompose.core.handshake.FontScaleCurve
import java.util.Locale

/**
 * The device's font scale [curve], [fontScale], and [locale] for the screen. A text takes all three from its
 * screen's scene and never from the `LocalDensity` around it, which server code may change.
 */
internal data class ScaledTextScene(
    val curve: FontScaleCurve,
    val fontScale: Float,
    val locale: Locale = Locale.US,
)
