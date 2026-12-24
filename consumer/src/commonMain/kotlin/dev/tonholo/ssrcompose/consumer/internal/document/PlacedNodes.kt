package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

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
        PlacedLayout(
            initial = PlacedGeometry.of(nodes = nodes, width = width, height = height, window = window),
            nodes = nodes,
        )
    }
    layout.update(nodes = nodes, width = width, height = height, window = window)
    Layout(
        content = { PlacedChildren(layout = layout, drawing = drawing) },
        modifier = modifier,
        measurePolicy = layout,
    )
}

/**
 * Draws each slot of [layout] under the key of its id. It runs again only when a child is added, removed or moved, or
 * [drawing] changes. Otherwise a [PlacedChild] recomposes alone when its node changes.
 */
@Composable
private fun PlacedChildren(layout: PlacedLayout, drawing: NodeDrawing) {
    layout.slots.fastForEach { slot ->
        key(slot.id) { PlacedChild(slot = slot, drawing = drawing) }
    }
}

@Composable
private fun PlacedChild(slot: ChildSlot, drawing: NodeDrawing) {
    drawing.Draw(node = slot.node)
}

/** The node of one child of a [PlacedNodes], in a state that only the scope drawing that child reads. */
internal class ChildSlot(val id: Int, node: DocumentNode) {
    var node: DocumentNode by mutableStateOf(value = node, policy = referentialEqualityPolicy())

    /** The row layer this child is drawn in, read and written only while placing. */
    var layer: RowLayer? = null
}

/** The box of each child in dp, kept apart from the children so that none of their content is held. */
internal class PlacedBoxes(
    val x: FloatArray,
    val y: FloatArray,
    val width: FloatArray,
    val height: FloatArray,
) {
    val size: Int get() = x.size

    fun hasSizeAt(position: Int, node: DocumentNode): Boolean =
        node.width == width[position] && node.height == height[position]

    fun hasPlaceAt(position: Int, node: DocumentNode): Boolean = node.x == x[position] && node.y == y[position]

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
        window?.state === other?.state &&
            window?.orientation == other?.orientation &&
            window?.layers === other?.layers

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
internal class PlacedLayout(initial: PlacedGeometry, nodes: List<DocumentNode>) : MeasurePolicy {
    private val measured = mutableStateOf(value = initial, policy = neverEqualPolicy())
    private val placed = mutableStateOf(value = initial, policy = neverEqualPolicy())
    private val childSlots = mutableStateOf(
        value = nodes.fastMap { node -> ChildSlot(id = node.id, node = node) }.toImmutableList(),
    )

    private val lastNodes = mutableStateOf(value = nodes, policy = referentialEqualityPolicy())

    /** One slot per child, in document order. */
    val slots: ImmutableList<ChildSlot> get() = childSlots.value

    /**
     * Writes the geometry of [nodes] to the states a difference from the last write reaches, and nothing otherwise.
     * The slots are written only for a child whose node is another object, and replaced when an id is added, removed
     * or moved.
     */
    fun update(nodes: List<DocumentNode>, width: Float, height: Float, window: ScrollWindow?) {
        val held = Snapshot.withoutReadObservation { placed.value }
        val changes = updateChildren(nodes = nodes, boxes = held.boxes)
        when {
            width != held.width || height != held.height || changes.resized -> {
                val geometry = PlacedGeometry.of(nodes = nodes, width = width, height = height, window = window)
                measured.value = geometry
                placed.value = geometry
            }
            changes.moved ->
                placed.value = PlacedGeometry.of(nodes = nodes, width = width, height = height, window = window)
            !held.hasSameWindowAs(other = window) -> placed.value = held.withWindow(window = window)
        }
    }

    private fun updateChildren(nodes: List<DocumentNode>, boxes: PlacedBoxes): ChildChanges {
        val last = Snapshot.withoutReadObservation { lastNodes.value }
        if (nodes === last) return ChildChanges(resized = false, moved = false)
        lastNodes.value = nodes
        return if (nodes.size == last.size) {
            updateReplacedNodes(last = last, nodes = nodes, boxes = boxes)
        } else {
            replaceSlots(nodes = nodes)
            ChildChanges(resized = true, moved = true)
        }
    }

    private fun updateReplacedNodes(
        last: List<DocumentNode>,
        nodes: List<DocumentNode>,
        boxes: PlacedBoxes,
    ): ChildChanges {
        val held = Snapshot.withoutReadObservation { childSlots.value }
        var resized = false
        var moved = false
        var sameIds = true
        forEachCandidate(last = last, nodes = nodes) { position ->
            val node = nodes[position]
            if (node !== last[position]) {
                if (!boxes.hasSizeAt(position = position, node = node)) resized = true
                if (!boxes.hasPlaceAt(position = position, node = node)) moved = true
                if (held[position].id == node.id) held[position].node = node else sameIds = false
            }
        }
        if (!sameIds) replaceSlots(nodes = nodes)
        return ChildChanges(resized = resized, moved = moved)
    }

    private fun replaceSlots(nodes: List<DocumentNode>) {
        val byId = Snapshot.withoutReadObservation { childSlots.value }.associateBy { slot -> slot.id }
        childSlots.value = nodes.fastMap { node ->
            byId[node.id]?.also { slot -> slot.node = node } ?: ChildSlot(id = node.id, node = node)
        }.toImmutableList()
    }

    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult =
        measureLaidOut(
            measurables = measurables,
            constraints = constraints,
            measured = measured.value,
            placed = placed::value,
            slots = childSlots::value,
        )
}

private class ChildChanges(val resized: Boolean, val moved: Boolean)

/** Calls [action] for each position where [nodes] may hold another node than [last], a list of the same size. */
private inline fun forEachCandidate(last: List<DocumentNode>, nodes: List<DocumentNode>, action: (Int) -> Unit) {
    val changed = (nodes as? ReconciledNodes)?.changesSince(list = last)
    if (changed == null) nodes.indices.forEach(action) else changed.forEach(action)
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
    return measureLaidOut(
        measurables = measurables,
        constraints = constraints,
        measured = geometry,
        placed = { geometry },
        slots = { emptyList() },
    )
}

private fun MeasureScope.measureLaidOut(
    measurables: List<Measurable>,
    constraints: Constraints,
    measured: PlacedGeometry,
    placed: () -> PlacedGeometry,
    slots: () -> List<ChildSlot>,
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
            val band = NearBand(
                window = window,
                measure = this@measureLaidOut,
                boxes = geometry.boxes,
                contentWidth = size.width,
            )
            placeNear(band = band, placeables = placeables, slots = slots(), layers = window.layers)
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
