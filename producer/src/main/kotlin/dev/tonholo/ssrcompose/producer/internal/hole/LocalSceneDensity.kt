package dev.tonholo.ssrcompose.producer.internal.hole

import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Density

/**
 * Provides the density of a producer screen's scene, which a server's own `LocalDensity` does not change, or null
 * outside a producer screen.
 */
internal val LocalSceneDensity: ProvidableCompositionLocal<Density?> = compositionLocalOf { null }
