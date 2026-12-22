package dev.tonholo.ssrcompose.consumer.testing

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import dev.tonholo.ssrcompose.consumer.ScreenRendering
import dev.tonholo.ssrcompose.consumer.internal.document.AppliedDocument
import dev.tonholo.ssrcompose.consumer.internal.screen.PendingHost
import dev.tonholo.ssrcompose.consumer.internal.screen.PendingMeasure
import dev.tonholo.ssrcompose.consumer.internal.screen.PendingScreen
import dev.tonholo.ssrcompose.consumer.internal.session.PendingDocument

/** [pending] in the host that `SsrScreen` gives it. */
internal fun hosted(pending: PendingDocument?):@Composable (AppliedDocument?, ScreenRendering) -> Unit =
    { shown, rendering ->
        val measure = remember { PendingMeasure(isPending = { true }, onConfirmed = rendering.reports.onConfirmed) }
        LaunchedEffect(measure, pending) { measure.follow(next = pending, shown = shown) }
        PendingHost(measure = measure, shown = shown, rendering = rendering)
    }

/** [pending] without its host, for a composition with no real layout, which the host needs. */
internal fun unhosted(pending: PendingDocument?): @Composable (AppliedDocument?, ScreenRendering) -> Unit =
    { shown, rendering ->
        if (pending != null) PendingScreen(pending = pending, shown = shown, rendering = rendering)
    }
