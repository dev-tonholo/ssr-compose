package dev.tonholo.ssrcompose.consumer.internal.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.Deferred

@Composable
internal actual fun HandledEffect(revision: Long, drawn: Deferred<Unit>, onHandled: (Long, Boolean) -> Unit) {
    val latestOnHandled = rememberUpdatedState(newValue = onHandled)
    LaunchedEffect(revision, drawn) {
        drawn.await()
        withFrameNanos { }
        latestOnHandled.value(revision, SHOWN)
    }
}
