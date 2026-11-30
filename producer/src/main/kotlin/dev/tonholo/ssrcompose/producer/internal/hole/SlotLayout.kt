package dev.tonholo.ssrcompose.producer.internal.hole

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth

/**
 * Lays out one slot of a [HoleLayout] with [name], always composing [content] and measuring its children under the
 * space reported for that slot.
 */
@Composable
internal fun SlotLayout(
    name: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(
        content = content,
        modifier = modifier
            .layoutId(layoutId = name)
            .semantics { this[SlotKey] = name },
        measurePolicy = SlotMeasurePolicy,
    )
}

private object SlotMeasurePolicy : MeasurePolicy {
    override fun MeasureScope.measure(
        measurables: List<Measurable>,
        constraints: Constraints,
    ): MeasureResult {
        val placeables = measurables.map { measurable -> measurable.measure(constraints = constraints) }
        val maxChildWidth = placeables.maxOfOrNull { it.width } ?: 0
        val maxChildHeight = placeables.maxOfOrNull { it.height } ?: 0
        val width = constraints.constrainWidth(width = maxChildWidth)
        val height = constraints.constrainHeight(height = maxChildHeight)
        return layout(width = width, height = height) {
            placeables.forEach { placeable -> placeable.place(x = 0, y = 0) }
        }
    }
}
