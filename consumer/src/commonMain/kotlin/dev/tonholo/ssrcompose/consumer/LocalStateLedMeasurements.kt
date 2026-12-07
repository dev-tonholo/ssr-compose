package dev.tonholo.ssrcompose.consumer

import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi

/** Enables state-led component measurements for the two-trees demo. */
@InternalSsrComposeApi
public val LocalStateLedMeasurements: ProvidableCompositionLocal<Boolean> = compositionLocalOf { false }
