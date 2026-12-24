package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalContext
import androidx.compose.runtime.CompositionLocalProvider
import dev.tonholo.ssrcompose.consumer.internal.document.LocalSwitcherRaising

/** Replays [content] with the locals captured for its slot copy, without the raising of the shown screen. */
@Composable
internal fun WithSlotLocals(context: CompositionLocalContext, content: @Composable () -> Unit) {
    CompositionLocalProvider(context = context) {
        CompositionLocalProvider(LocalSwitcherRaising provides null, content = content)
    }
}
