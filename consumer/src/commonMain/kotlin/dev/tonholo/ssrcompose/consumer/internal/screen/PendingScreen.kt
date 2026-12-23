package dev.tonholo.ssrcompose.consumer.internal.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.ScreenRendering
import dev.tonholo.ssrcompose.consumer.UnreadableReportEffect
import dev.tonholo.ssrcompose.consumer.internal.document.AppliedDocument
import dev.tonholo.ssrcompose.consumer.internal.measure.ComponentOwners
import dev.tonholo.ssrcompose.consumer.internal.measure.MeasureCollector
import dev.tonholo.ssrcompose.consumer.internal.measure.MeasureSources
import dev.tonholo.ssrcompose.consumer.internal.measure.MeasuredSizes
import dev.tonholo.ssrcompose.consumer.internal.measure.MeasuringDocument
import dev.tonholo.ssrcompose.consumer.internal.measure.ShownComponents
import dev.tonholo.ssrcompose.consumer.internal.measure.rememberDocumentComponents
import dev.tonholo.ssrcompose.consumer.internal.measure.rememberMeasuredSizes
import dev.tonholo.ssrcompose.consumer.internal.measure.rememberMeasuredTree
import dev.tonholo.ssrcompose.consumer.internal.measure.rememberPlacedProblems
import dev.tonholo.ssrcompose.consumer.internal.session.PendingDocument
import dev.tonholo.ssrcompose.consumer.rememberIsMeasurable

/**
 * Checks and measures the latest pending revision while the live screen stays on its shown document.
 * [onComposed] gets what decides about the revision before a frame does.
 */
@Composable
internal fun PendingScreen(
    pending: PendingDocument,
    shown: AppliedDocument?,
    rendering: ScreenRendering,
    modifier: Modifier = Modifier,
    awaitSizes: suspend () -> Unit = {},
    onComposed: (MeasureCollector, PlacedProblems, MeasuredSizes) -> Unit = { _, _, _ -> },
) {
    if (!rememberIsMeasurable(applied = pending.applied)) {
        UnreadableReportEffect(revision = pending.revision, report = rendering.reports.onUnreadable)
        return
    }
    val sizes = rememberMeasuredSizes()
    val owners = rememberOwners(shown = shown, pending = pending, rendering = rendering)
    val collector = rememberReportingCollector(
        pending = pending,
        owners = owners,
        sizes = sizes,
        rendering = rendering,
        awaitSizes = awaitSizes,
    )
    val problems = rememberPlacedProblems(
        revision = pending.revision,
        applied = pending.applied,
        onMismatch = rendering.reports.onMismatch,
    )
    SideEffect { onComposed(collector, problems, sizes) }
    val latestOwners = rememberUpdatedState(newValue = owners)
    val owns = { id: Int -> latestOwners.value.value.measuresOffScreen(id = id) }
    val components = rememberDocumentComponents(components = rendering.components, fonts = pending.fonts)
    val tree = rememberMeasuredTree(components = components, problems = problems, sizes = sizes, owns = owns)
    MeasuringDocument(owners = owners.value, tree = tree, shownSizes = rendering.shownSizes, modifier = modifier)
}

@Composable
private fun rememberOwners(
    shown: AppliedDocument?,
    pending: PendingDocument,
    rendering: ScreenRendering,
): State<ComponentOwners> {
    val density = LocalDensity.current
    return remember(shown, pending, rendering.shownSizes, rendering.stateLed, density) {
        derivedStateOf {
            ComponentOwners(
                shown = ShownComponents(
                    applied = shown,
                    composedIds = rendering.shownSizes.composedIds,
                    stateLedIds = rendering.stateLed?.ids.orEmpty(),
                ),
                latest = pending.applied,
                toPixels = { dp -> with(density) { dp.dp.roundToPx() } },
                changedIds = pending.changedIds,
            )
        }
    }
}

@Composable
private fun rememberReportingCollector(
    pending: PendingDocument,
    owners: State<ComponentOwners>,
    sizes: MeasuredSizes,
    rendering: ScreenRendering,
    awaitSizes: suspend () -> Unit,
): MeasureCollector {
    val density = LocalDensity.current
    val report = rememberUpdatedState(newValue = rendering.reports.onReport)
    val handled = rememberUpdatedState(newValue = rendering.reports.onHandled)
    val confirmed = rememberUpdatedState(newValue = rendering.reports.onConfirmed)
    val collector = remember(
        pending,
        owners,
        sizes,
        density,
        rendering.shownSizes,
        rendering.stateLed,
        rendering.unsettled,
    ) {
        MeasureCollector(
            applied = pending.applied,
            changes = pending.changes,
            density = density,
            sources = MeasureSources(
                shown = rendering.shownSizes,
                pending = MeasureSources.PendingMeasurements(sizes = sizes, owners = owners),
                stateLed = rendering.stateLed,
            ),
            send = { components -> report.value(pending.revision, components) },
            unsettled = rendering.unsettled,
        )
    }
    LaunchedEffect(collector) {
        collector.collect(
            awaitSizes = awaitSizes,
            onFirstFlush = { isConfirmed ->
                if (isConfirmed) {
                    confirmed.value(pending.revision)
                } else {
                    handled.value(pending.revision, false)
                }
            },
        )
    }
    return collector
}
