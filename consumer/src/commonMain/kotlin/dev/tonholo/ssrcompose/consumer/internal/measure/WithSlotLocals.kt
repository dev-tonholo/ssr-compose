package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalContext
import androidx.compose.runtime.CompositionLocalProvider

/** Replays [content] with the locals captured for its slot copy. */
@Composable
internal fun WithSlotLocals(context: CompositionLocalContext, content: @Composable () -> Unit) {
    CompositionLocalProvider(context = context, content = content)
}
