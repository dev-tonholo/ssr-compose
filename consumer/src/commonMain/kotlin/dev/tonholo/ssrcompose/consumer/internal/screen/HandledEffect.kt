package dev.tonholo.ssrcompose.consumer.internal.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred

private const val SHOWN = true

/**
 * Tells [onHandled] that [revision] was shown, at the start of the frame after the one that first drew it.
 * The first draw is [drawn], completed by [completingOnDraw].
 */
@Composable
internal fun HandledEffect(revision: Long, drawn: Deferred<Unit>, onHandled: (Long, Boolean) -> Unit) {
    val latestOnHandled = rememberUpdatedState(newValue = onHandled)
    LaunchedEffect(revision, drawn) {
        drawn.await()
        withFrameNanos { }
        latestOnHandled.value(revision, SHOWN)
    }
}

/** Completes [drawn] when this is drawn. */
internal fun Modifier.completingOnDraw(drawn: CompletableDeferred<Unit>): Modifier =
    this then Modifier.drawWithContent {
        drawContent()
        drawn.complete(value = Unit)
    }
