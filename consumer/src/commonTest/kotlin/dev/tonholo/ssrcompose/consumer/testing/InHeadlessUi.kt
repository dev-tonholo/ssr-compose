package dev.tonholo.ssrcompose.consumer.testing

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

/** Provides what a layout node reads, so UI composables compose without a UI. */
@Composable
fun InHeadlessUi(content: @Composable () -> Unit) {
    prepareHeadlessGraphics()
    CompositionLocalProvider(
        LocalDensity provides Density(density = 1f),
        LocalLayoutDirection provides LayoutDirection.Ltr,
        LocalViewConfiguration provides FakeViewConfiguration,
        content = content,
    )
}
