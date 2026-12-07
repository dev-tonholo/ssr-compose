package dev.tonholo.ssrcompose.samples.app.components

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Displays the current count from the server. */
@Composable
internal fun Ticker(count: Long, modifier: Modifier = Modifier) {
    BasicText(text = count.toString(), modifier = modifier)
}
