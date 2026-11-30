package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.consumer.internal.document.BoundComponent
import dev.tonholo.ssrcompose.consumer.internal.document.depthFirst
import dev.tonholo.ssrcompose.consumer.internal.document.isMeasurableAt
import dev.tonholo.ssrcompose.consumer.internal.screen.PlacedProblems
import dev.tonholo.ssrcompose.consumer.internal.screen.drawnChildren
import dev.tonholo.ssrcompose.consumer.internal.session.PendingDocument
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import kotlinx.coroutines.flow.filterNotNull

/**
 * Remembers one [MeasureCollector] per ([revision], [document], density) and runs collection only while [enabled].
 * Keeping the same collector instance when [enabled] toggles avoids recomposing or remeasuring wrapped components.
 */
@Composable
internal fun rememberDocumentCollector(
    revision: Long,
    document: ScreenDocument,
    enabled: Boolean,
    onReport: (revision: Long, components: List<Measurement>) -> Unit,
): MeasureCollector {
    val density = LocalDensity.current
    val latestOnReport by rememberUpdatedState(newValue = onReport)
    val collector = remember(revision, document, density) {
        MeasureCollector(
            revision = revision,
            document = document,
            density = density,
            send = { reportRevision, batch -> latestOnReport(reportRevision, batch) },
        )
    }
    LaunchedEffect(collector, enabled) { if (enabled) collector.collect() }
    return collector
}

/** Remembers [PlacedProblems] and reports the first failing component of [document] in draw order. */
@Composable
internal fun rememberPlacedProblems(
    revision: Long,
    document: ScreenDocument,
    onMismatch: (revision: Long, component: String) -> Unit,
): PlacedProblems {
    val problems = remember { PlacedProblems() }
    val latestOnMismatch by rememberUpdatedState(newValue = onMismatch)
    LaunchedEffect(problems, revision, document) {
        snapshotFlow { problems.firstComponent(document = document) }
            .filterNotNull()
            .collect { component -> latestOnMismatch(revision, component) }
    }
    return problems
}

/** Measures each child unconstrained and places nothing. */
internal val offScreenMeasuringPolicy: MeasurePolicy = MeasurePolicy { measurables, _ ->
    measurables.forEach { measurable -> measurable.measure(constraints = Constraints()) }
    layout(width = 0, height = 0) {}
}

/**
 * Measures [pending]'s top-level components off-screen without placing anything or exposing semantics.
 * Reports [onUnreadable] instead when the document cannot be measured at the current density.
 */
@Composable
internal fun MeasuringDocument(
    pending: PendingDocument,
    bindings: ComponentBindings,
    onReport: (revision: Long, components: List<Measurement>) -> Unit = { _, _ -> },
    onMismatch: (revision: Long, component: String) -> Unit = { _, _ -> },
    onUnreadable: (revision: Long) -> Unit = {},
) {
    val density = LocalDensity.current
    val measurable = remember(pending.document, density) { pending.document.isMeasurableAt(density = density) }
    if (!measurable) {
        val latestOnUnreadable by rememberUpdatedState(newValue = onUnreadable)
        LaunchedEffect(pending) { latestOnUnreadable(pending.revision) }
        return
    }
    val collector = rememberDocumentCollector(
        revision = pending.revision,
        document = pending.document,
        enabled = true,
        onReport = onReport,
    )
    val problems = rememberPlacedProblems(
        revision = pending.revision,
        document = pending.document,
        onMismatch = onMismatch,
    )
    val components = remember(pending.document) {
        pending.document.root.depthFirst { node -> node.drawnChildren }
            .filterIsInstance<DocumentNode.Component>()
            .toList()
    }
    OffScreenMeasuringLayout(components = components, bindings = bindings, collector = collector, problems = problems)
}

@Composable
private fun OffScreenMeasuringLayout(
    components: List<DocumentNode.Component>,
    bindings: ComponentBindings,
    collector: MeasureCollector,
    problems: PlacedProblems,
) {
    Layout(
        content = {
            components.forEach { node ->
                key(node.id) {
                    MeasuredComponent(node = node, collector = collector) {
                        val reporter = remember(problems, node.id) { problems.reporterFor(id = node.id) }
                        BoundComponent(node = node, bindings = bindings, reporter = reporter)
                    }
                }
            }
        },
        modifier = Modifier.clearAndSetSemantics {},
        measurePolicy = offScreenMeasuringPolicy,
    )
}
