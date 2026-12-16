package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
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
import dev.tonholo.ssrcompose.consumer.internal.document.AppliedDocument
import dev.tonholo.ssrcompose.consumer.internal.screen.PlacedProblems
import dev.tonholo.ssrcompose.consumer.internal.session.SessionState
import dev.tonholo.ssrcompose.core.document.Measurement
import kotlinx.coroutines.flow.filterNotNull

/** Runs the shown collector while there is no pending revision. */
@Composable
internal fun rememberShownCollector(
    shown: SessionState.Showing,
    sources: MeasureSources,
    enabled: Boolean,
    onReport: (revision: Long, components: List<Measurement>) -> Unit,
    unsettled: UnsettledComponents? = null,
): MeasureCollector {
    val density = LocalDensity.current
    val latestOnReport by rememberUpdatedState(newValue = onReport)
    val latestRevision by rememberUpdatedState(newValue = shown.revision)
    val resolvedUnsettled = unsettled ?: remember { UnsettledComponents() }
    val collector = remember(sources, density, resolvedUnsettled) {
        MeasureCollector(
            density = density,
            sources = sources,
            send = { batch -> latestOnReport(latestRevision, batch) },
            unsettled = resolvedUnsettled,
        )
    }
    SideEffect { collector.show(revision = shown.revision, applied = shown.applied, changes = shown.changes) }
    LaunchedEffect(collector, enabled) { if (enabled) collector.collect() }
    return collector
}

/** Remembers [PlacedProblems] and reports the first failing component of [applied] in draw order. */
@Composable
internal fun rememberPlacedProblems(
    revision: Long,
    applied: AppliedDocument,
    onMismatch: (revision: Long, component: String) -> Unit,
): PlacedProblems {
    val problems = remember { PlacedProblems() }
    val latestOnMismatch by rememberUpdatedState(newValue = onMismatch)
    LaunchedEffect(problems, revision, applied) {
        snapshotFlow { problems.firstComponent(applied = applied) }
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

/** Measures the off-screen owners without placing their content. */
@Composable
internal fun MeasuringDocument(
    owners: ComponentOwners,
    tree: MeasuredTree,
    shownSizes: MeasuredSizes,
    modifier: Modifier = Modifier,
) {
    Layout(
        content = {
            owners.offScreenComponents.forEach { component ->
                key(component.node.id) {
                    when (val placement = component.placement) {
                        ComponentOwners.Placement.Root -> tree.Component(node = component.node)
                        is ComponentOwners.Placement.OffScreenParent -> Unit
                        is ComponentOwners.Placement.ShownSlot -> {
                            WithShownSlotLocals(placement = placement, owners = owners, shownSizes = shownSizes) {
                                tree.Component(node = component.node)
                            }
                        }
                    }
                }
            }
        },
        modifier = modifier.clearAndSetSemantics {},
        measurePolicy = offScreenMeasuringPolicy,
    )
}

@Composable
private fun WithShownSlotLocals(
    placement: ComponentOwners.Placement.ShownSlot,
    owners: ComponentOwners,
    shownSizes: MeasuredSizes,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val space = owners.shownNode(id = placement.componentId)?.slots?.get(key = placement.name)?.space
    val context = shownSizes.localsOf(componentId = placement.componentId, slot = placement.name) { constraints ->
        space != null && constraints.matchesInPx(space = space, density = density)
    }
    if (context != null) WithSlotLocals(context = context, content = content)
}
