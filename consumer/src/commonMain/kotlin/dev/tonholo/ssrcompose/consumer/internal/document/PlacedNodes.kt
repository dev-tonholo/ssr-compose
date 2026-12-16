package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.constrain
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEach
import androidx.compose.ui.util.fastForEachIndexed
import androidx.compose.ui.util.fastMap
import androidx.compose.ui.util.fastMapIndexed
import dev.tonholo.ssrcompose.core.document.DocumentNode

/**
 * The one layout that places document nodes. Each of [nodes] is measured at its own width and height and placed at
 * its own x and y, in dp from the top-left corner of this layout, which is [width] by [height] dp.
 *
 * [content] must draw each node as exactly one layout, such as [NodeBox] or another [PlacedNodes].
 * With a [window], only the nodes near what it shows are placed; every node is still composed and measured.
 */
@Composable
internal fun PlacedNodes(
    nodes: List<DocumentNode>,
    width: Float,
    height: Float,
    modifier: Modifier = Modifier,
    window: ScrollWindow? = null,
    content: @Composable (node: DocumentNode) -> Unit,
) {
    Layout(
        content = { nodes.fastForEach { node -> key(node.id) { content(node) } } },
        modifier = modifier,
    ) { measurables, constraints ->
        measurePlacedNodes(
            measurables = measurables,
            constraints = constraints,
            nodes = nodes,
            width = width,
            height = height,
            window = window,
        )
    }
}

/** The measure pass of [PlacedNodes]. */
internal fun MeasureScope.measurePlacedNodes(
    measurables: List<Measurable>,
    constraints: Constraints,
    nodes: List<DocumentNode>,
    width: Float,
    height: Float,
    window: ScrollWindow? = null,
): MeasureResult {
    val placeables = measurables.fastMapIndexed { index, measurable ->
        val node = nodes[index]
        measurable.measure(constraints = fixedConstraints(width = node.width, height = node.height))
    }
    val size = constraints.constrain(size = IntSize(width = width.dp.roundToPx(), height = height.dp.roundToPx()))
    return layout(width = size.width, height = size.height) {
        if (window == null) {
            placeables.fastForEachIndexed { index, placeable ->
                val node = nodes[index]
                placeable.place(x = node.x.dp.roundToPx(), y = node.y.dp.roundToPx())
            }
        } else {
            placeNear(
                window = window,
                measure = this@measurePlacedNodes,
                placeables = placeables,
                nodes = nodes,
                contentWidth = size.width,
            )
        }
    }
}

/**
 * Holds what a text or an app component draws, in the box its [PlacedNodes] gives it, from its top-left corner.
 * It takes its place in [PlacedNodes] also when it draws nothing.
 */
@Composable
internal fun NodeBox(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val placeables = measurables.fastMap { measurable -> measurable.measure(constraints = constraints) }
        layout(width = constraints.minWidth, height = constraints.minHeight) {
            placeables.fastForEach { placeable -> placeable.place(x = 0, y = 0) }
        }
    }
}

private fun Density.fixedConstraints(width: Float, height: Float): Constraints =
    Constraints.fixed(width = width.dp.roundToPx(), height = height.dp.roundToPx())
