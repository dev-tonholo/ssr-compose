package dev.tonholo.ssrcompose.samples.app.showcase

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import dev.tonholo.ssrcompose.consumer.LocalStateLedMeasurements
import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi

/** Hosts the showcase screen edge to edge with state-led measurements on, so server content follows the cards. */
@OptIn(InternalSsrComposeApi::class)
@Composable
internal fun ShowcaseScreen(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier = modifier.fillMaxSize().background(color = ShowcaseBackground)) {
        CompositionLocalProvider(LocalStateLedMeasurements provides true) {
            Box(modifier = Modifier.fillMaxSize().navigationBarsPadding()) { content() }
        }
    }
}
