package dev.tonholo.ssrcompose.consumer.internal.screen

import android.view.Choreographer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.Deferred

/** Asks the platform for the frame, because the clock of the recomposer costs one more frame per update. */
@Composable
internal actual fun HandledEffect(revision: Long, drawn: Deferred<Unit>, onHandled: (Long, Boolean) -> Unit) {
    val latestOnHandled = rememberUpdatedState(newValue = onHandled)
    DisposableEffect(revision, drawn) {
        val report = Choreographer.FrameCallback { latestOnHandled.value(revision, SHOWN) }
        var choreographer: Choreographer? = null
        val posting = drawn.invokeOnCompletion {
            choreographer = Choreographer.getInstance().apply { postFrameCallback(report) }
        }
        onDispose {
            posting.dispose()
            choreographer?.removeFrameCallback(report)
        }
    }
}
