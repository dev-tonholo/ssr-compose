package dev.tonholo.ssrcompose.consumer.internal.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.util.fastForEach
import androidx.compose.ui.util.fastMap
import dev.tonholo.ssrcompose.consumer.ScreenRendering
import dev.tonholo.ssrcompose.consumer.internal.document.AppliedDocument

private const val PENDING_SLOT = "pending"

/** Gives the pending screen a slot of its own, off screen and with no size. */
@Composable
internal fun PendingHost(
    measure: PendingMeasure,
    shown: AppliedDocument?,
    rendering: ScreenRendering,
    modifier: Modifier = Modifier,
) {
    val content = rememberSlotContent(measure = measure, shown = shown, rendering = rendering)
    Layout(
        content = {
            SubcomposeLayout(state = measure.slots) {
                val held = measure.held != null
                placedWithNoSize(
                    measurables = if (held) subcompose(slotId = PENDING_SLOT, content = content) else emptyList(),
                )
            }
        },
        modifier = modifier,
        measurePolicy = NoSizeMeasurePolicy,
    )
}

/** The one content object of the slot, kept as long as [measure] is. */
@Composable
private fun rememberSlotContent(
    measure: PendingMeasure,
    shown: AppliedDocument?,
    rendering: ScreenRendering,
): @Composable () -> Unit {
    val latestShown = rememberUpdatedState(newValue = shown)
    val latestRendering = rememberUpdatedState(newValue = rendering)
    return remember<@Composable () -> Unit>(measure) {
        {
            measure.held?.let { pending ->
                PendingScreen(pending = pending, shown = latestShown.value, rendering = latestRendering.value)
            }
        }
    }
}

private fun MeasureScope.placedWithNoSize(measurables: List<Measurable>): MeasureResult {
    val placeables = measurables.fastMap { measurable -> measurable.measure(constraints = Constraints()) }
    return layout(width = 0, height = 0) {
        placeables.fastForEach { placeable -> placeable.place(x = 0, y = 0) }
    }
}

/** Takes no size, and answers zero to intrinsic queries without asking its content. */
private object NoSizeMeasurePolicy : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult =
        placedWithNoSize(measurables = measurables)

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int) = 0

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int) = 0

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int) = 0

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int) = 0
}
