package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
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
 * It is measured again only when a size or the number of nodes changes, and placed again only when a node moves or
 * [window] changes. Children that are reordered at the same geometry are measured again by Compose itself:
 * `LayoutNode.move` invalidates the measurements (Compose UI 1.13.0).
 *
 * [drawing] must draw each node as exactly one layout, such as [NodeBox] or another [PlacedNodes].
 * With a [window], only the nodes near what it shows are placed; every node is still composed and measured.
 */
@Composable
internal fun PlacedNodes(
    nodes: List<DocumentNode>,
    width: Float,
    height: Float,
    drawing: NodeDrawing,
    modifier: Modifier = Modifier,
    window: ScrollWindow? = null,
) {
    val layout = remember {
        PlacedLayout(initial = PlacedGeometry.of(nodes = nodes, width = width, height = height, window = window))
    }
    layout.update(nodes = nodes, width = width, height = height, window = window)
    Layout(
        content = { nodes.fastForEach { node -> key(node.id) { drawing.Draw(node = node) } } },
        modifier = modifier,
        measurePolicy = layout,
    )
}

/** The box of each child in dp, kept apart from the children so that none of their content is held. */
internal class PlacedBoxes(
    val x: FloatArray,
    val y: FloatArray,
    val width: FloatArray,
    val height: FloatArray,
) {
    val size: Int get() = x.size

    fun hasSizesOf(nodes: List<DocumentNode>): Boolean =
        nodes.size == size && nodes.indices.all { position ->
            nodes[position].width == width[position] && nodes[position].height == height[position]
        }

    fun hasPlacesOf(nodes: List<DocumentNode>): Boolean =
        nodes.indices.all { position -> nodes[position].x == x[position] && nodes[position].y == y[position] }

    companion object {
        fun of(nodes: List<DocumentNode>) = PlacedBoxes(
            x = FloatArray(size = nodes.size) { nodes[it].x },
            y = FloatArray(size = nodes.size) { nodes[it].y },
            width = FloatArray(size = nodes.size) { nodes[it].width },
            height = FloatArray(size = nodes.size) { nodes[it].height },
        )
    }
}

/** What [PlacedNodes] lays out: the [boxes] of its children in a layout of [width] by [height] dp, near [window]. */
internal class PlacedGeometry(
    val boxes: PlacedBoxes,
    val width: Float,
    val height: Float,
    val window: ScrollWindow?,
) {
    fun withWindow(window: ScrollWindow?) =
        PlacedGeometry(boxes = boxes, width = width, height = height, window = window)

    fun hasSameWindowAs(other: ScrollWindow?): Boolean =
        window?.state === other?.state && window?.orientation == other?.orientation

    companion object {
        fun of(nodes: List<DocumentNode>, width: Float, height: Float, window: ScrollWindow?) =
            PlacedGeometry(boxes = PlacedBoxes.of(nodes = nodes), width = width, height = height, window = window)
    }
}

/**
 * The measure policy of one [PlacedNodes], kept for as long as the node lives.
 * Compose measures a node again when what its policy read while measuring changes, and places it again when what it
 * read while placing changes. So the sizes are in one state, read when measuring, and the places in another, read
 * when placing, and [update] writes only the one a change reaches.
 */
internal class PlacedLayout(initial: PlacedGeometry) : MeasurePolicy {
    private val measured = mutableStateOf(value = initial, policy = neverEqualPolicy())
    private val placed = mutableStateOf(value = initial, policy = neverEqualPolicy())

    /** Writes the geometry of [nodes] to the states a difference from the last write reaches, and nothing otherwise. */
    fun update(nodes: List<DocumentNode>, width: Float, height: Float, window: ScrollWindow?) {
        val held = Snapshot.withoutReadObservation { placed.value }
        when {
            width != held.width || height != held.height || !held.boxes.hasSizesOf(nodes = nodes) -> {
                val geometry = PlacedGeometry.of(nodes = nodes, width = width, height = height, window = window)
                measured.value = geometry
                placed.value = geometry
            }
            !held.boxes.hasPlacesOf(nodes = nodes) ->
                placed.value = PlacedGeometry.of(nodes = nodes, width = width, height = height, window = window)
            !held.hasSameWindowAs(other = window) -> placed.value = held.withWindow(window = window)
        }
    }

    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult =
        measureLaidOut(
            measurables = measurables,
            constraints = constraints,
            measured = measured.value,
            placed = placed::value,
        )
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
    val geometry = PlacedGeometry.of(nodes = nodes, width = width, height = height, window = window)
    return measureLaidOut(measurables = measurables, constraints = constraints, measured = geometry) { geometry }
}

private fun MeasureScope.measureLaidOut(
    measurables: List<Measurable>,
    constraints: Constraints,
    measured: PlacedGeometry,
    placed: () -> PlacedGeometry,
): MeasureResult {
    val placeables = measurables.fastMapIndexed { index, measurable ->
        measurable.measure(
            constraints = fixedConstraints(width = measured.boxes.width[index], height = measured.boxes.height[index]),
        )
    }
    val size = constraints.constrain(
        size = IntSize(width = measured.width.dp.roundToPx(), height = measured.height.dp.roundToPx()),
    )
    return layout(width = size.width, height = size.height) {
        val geometry = placed()
        val window = geometry.window
        if (window == null) {
            placeables.fastForEachIndexed { index, placeable ->
                placeable.place(
                    x = geometry.boxes.x[index].dp.roundToPx(),
                    y = geometry.boxes.y[index].dp.roundToPx(),
                )
            }
        } else {
            placeNear(
                window = window,
                measure = this@measureLaidOut,
                placeables = placeables,
                boxes = geometry.boxes,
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
