package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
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
import androidx.compose.ui.util.fastForEach
import androidx.compose.ui.util.fastMap
import androidx.compose.ui.util.fastMaxOfOrNull
import dev.tonholo.ssrcompose.consumer.internal.document.componentConstraintsOrNull
import dev.tonholo.ssrcompose.core.document.DocumentNode

/**
 * Measures [content] under [node]'s constraints, reports the size to [sizes], places at 0, 0,
 * and takes the size given by its parent.
 */
@Composable
internal fun MeasuredComponent(
    node: DocumentNode.Component,
    sizes: MeasuredSizes?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (sizes != null) {
        DisposableEffect(sizes, node.id) {
            sizes.componentComposed(id = node.id)
            onDispose { sizes.componentGone(id = node.id) }
        }
    }
    Layout(
        content = content,
        modifier = modifier,
        measurePolicy = remember(node, sizes) { measuredComponentPolicy(node = node, sizes = sizes) },
    )
}

/**
 * [MeasurePolicy] for [MeasuredComponent]. Intrinsics delegate directly to children so an intrinsic query
 * never records a measurement to [sizes].
 */
internal fun measuredComponentPolicy(node: DocumentNode.Component, sizes: MeasuredSizes?): MeasurePolicy =
    object : MeasurePolicy {
        override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
            val componentConstraints = componentConstraintsOrNull(node = node) ?: Constraints()
            val placeables = measurables.fastMap { measurable ->
                measurable.measure(constraints = componentConstraints)
            }
            val measuredSize = componentConstraints.constrain(
                size = IntSize(
                    width = placeables.fastMaxOfOrNull { placeable -> placeable.width } ?: 0,
                    height = placeables.fastMaxOfOrNull { placeable -> placeable.height } ?: 0,
                ),
            )
            sizes?.componentMeasured(node = node, size = measuredSize, density = density)
            val layoutSize = constraints.constrain(size = measuredSize)
            return layout(width = layoutSize.width, height = layoutSize.height) {
                placeables.fastForEach { placeable -> placeable.place(x = 0, y = 0) }
            }
        }

        override fun IntrinsicMeasureScope.minIntrinsicWidth(
            measurables: List<IntrinsicMeasurable>,
            height: Int,
        ): Int = measurables.fastMaxOfOrNull { measurable -> measurable.minIntrinsicWidth(height = height) } ?: 0

        override fun IntrinsicMeasureScope.maxIntrinsicWidth(
            measurables: List<IntrinsicMeasurable>,
            height: Int,
        ): Int = measurables.fastMaxOfOrNull { measurable -> measurable.maxIntrinsicWidth(height = height) } ?: 0

        override fun IntrinsicMeasureScope.minIntrinsicHeight(
            measurables: List<IntrinsicMeasurable>,
            width: Int,
        ): Int = measurables.fastMaxOfOrNull { measurable -> measurable.minIntrinsicHeight(width = width) } ?: 0

        override fun IntrinsicMeasureScope.maxIntrinsicHeight(
            measurables: List<IntrinsicMeasurable>,
            width: Int,
        ): Int = measurables.fastMaxOfOrNull { measurable -> measurable.maxIntrinsicHeight(width = width) } ?: 0
    }
