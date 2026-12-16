package dev.tonholo.ssrcompose.producer.internal.text

import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf

/**
 * Provides the [ServerTextLayout] for a producer screen, or null outside a producer screen.
 */
internal val LocalServerTextLayout: ProvidableCompositionLocal<ServerTextLayout?> =
    compositionLocalOf { null }
