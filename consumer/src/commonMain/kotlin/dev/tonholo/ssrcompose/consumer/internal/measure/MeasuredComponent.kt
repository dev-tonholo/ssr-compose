package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.constrain
import dev.tonholo.ssrcompose.consumer.internal.document.componentConstraintsOrNull
import dev.tonholo.ssrcompose.core.document.DocumentNode

/**
 * Measures [content] under [node]'s constraints, reports the size to [collector], places at 0, 0,
 * and takes the size given by its parent.
 */
@Composable
internal fun MeasuredComponent(
    node: DocumentNode.Component,
    collector: MeasureCollector?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(
        content = content,
        modifier = modifier,
        measurePolicy = measuredComponentPolicy(node = node, collector = collector),
    )
}

/**
 * [MeasurePolicy] for [MeasuredComponent]. Intrinsics delegate directly to children so an intrinsic query
 * never records a measurement to [collector].
 */
internal fun measuredComponentPolicy(node: DocumentNode.Component, collector: MeasureCollector?): MeasurePolicy =
    object : MeasurePolicy {
        override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
            val componentConstraints = componentConstraintsOrNull(node = node) ?: Constraints()
            val placeables = measurables.map { measurable -> measurable.measure(constraints = componentConstraints) }
            val measuredSize = componentConstraints.constrain(
                size = IntSize(
                    width = placeables.maxOfOrNull { placeable -> placeable.width } ?: 0,
                    height = placeables.maxOfOrNull { placeable -> placeable.height } ?: 0,
                ),
            )
            collector?.componentMeasured(id = node.id, size = measuredSize)
            val layoutSize = constraints.constrain(size = measuredSize)
            return layout(width = layoutSize.width, height = layoutSize.height) {
                placeables.forEach { placeable -> placeable.place(x = 0, y = 0) }
            }
        }

        override fun IntrinsicMeasureScope.minIntrinsicWidth(
            measurables: List<IntrinsicMeasurable>,
            height: Int,
        ): Int = measurables.maxOfOrNull { measurable -> measurable.minIntrinsicWidth(height = height) } ?: 0

        override fun IntrinsicMeasureScope.maxIntrinsicWidth(
            measurables: List<IntrinsicMeasurable>,
            height: Int,
        ): Int = measurables.maxOfOrNull { measurable -> measurable.maxIntrinsicWidth(height = height) } ?: 0

        override fun IntrinsicMeasureScope.minIntrinsicHeight(
            measurables: List<IntrinsicMeasurable>,
            width: Int,
        ): Int = measurables.maxOfOrNull { measurable -> measurable.minIntrinsicHeight(width = width) } ?: 0

        override fun IntrinsicMeasureScope.maxIntrinsicHeight(
            measurables: List<IntrinsicMeasurable>,
            width: Int,
        ): Int = measurables.maxOfOrNull { measurable -> measurable.maxIntrinsicHeight(width = width) } ?: 0
    }
