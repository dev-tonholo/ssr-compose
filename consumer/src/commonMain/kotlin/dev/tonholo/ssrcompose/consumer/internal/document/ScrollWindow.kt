package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.foundation.ScrollState
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.core.document.DocumentNode

/** How many viewports before and after what is visible a child of a scroll is still placed. */
internal const val NEAR_VIEWPORTS = 1

/** Where a scroll is and where its children are, which is all it takes to place only the children near it. */
internal class ScrollWindow(
    val state: ScrollState,
    val orientation: DocumentNode.Scroll.Orientation,
    val index: ScrollIndex,
    val layers: RowLayers? = null,
)

/**
 * The children of [boxes] near what [window] shows: each one whose own box meets the band from [NEAR_VIEWPORTS]
 * viewports before what is visible to [NEAR_VIEWPORTS] after it. The scroll offset is read here.
 *
 * @param contentWidth the width in px of the layout that holds the children.
 */
internal class NearBand(
    window: ScrollWindow,
    val measure: MeasureScope,
    val boxes: PlacedBoxes,
    contentWidth: Int,
) {
    val horizontal = window.orientation == DocumentNode.Scroll.Orientation.Horizontal
    val bandStart: Int
    val bandEnd: Int
    val nearChildren: IntArray

    init {
        val viewport = window.state.viewportSize
        val mirrored = horizontal && measure.layoutDirection == LayoutDirection.Rtl
        val visibleStart = if (mirrored) contentWidth - viewport - window.state.value else window.state.value
        bandStart = visibleStart - NEAR_VIEWPORTS * viewport
        bandEnd = visibleStart + viewport + NEAR_VIEWPORTS * viewport
        nearChildren = window.index.childrenBetween(
            start = (bandStart - 1) / measure.density,
            end = (bandEnd + 1) / measure.density,
        )
    }

    /** Runs [action] for each near child, in document order, with the place of its box in px. */
    inline fun forEachChild(action: (position: Int, x: Int, y: Int) -> Unit) {
        for (position in nearChildren) {
            with(measure) {
                val x = boxes.x[position].dp.roundToPx()
                val y = boxes.y[position].dp.roundToPx()
                val start = if (horizontal) x else y
                val length = if (horizontal) boxes.width[position] else boxes.height[position]
                val end = start + length.dp.roundToPx()
                if (end > bandStart && start < bandEnd) action(position, x, y)
            }
        }
    }
}

/**
 * Places each near child of [band] in [placeables] at its own x and y, and no other child.
 * With [layers], each near child is drawn in the layer its slot in [slots] holds or is given here.
 * A layer goes from one row to another only here, after every row that stays near has kept its own.
 * A lookahead pass places the children without layers and leaves [layers] as they are.
 * A pass with no [Placeable.PlacementScope.coordinates], which only computes alignment lines, also leaves [layers]
 * as they are, and places each child in the layer it already holds.
 */
internal fun Placeable.PlacementScope.placeNear(
    band: NearBand,
    placeables: List<Placeable>,
    slots: List<ChildSlot>,
    layers: RowLayers?,
) {
    if (layers == null || band.measure.isLookingAhead) {
        band.forEachChild { position, x, y -> placeables[position].place(x = x, y = y) }
        return
    }
    val drawn = coordinates != null
    if (drawn) {
        layers.beginPass()
        band.forEachChild { position, _, _ -> layers.keep(row = slots[position]) }
        layers.takeBackFromLeftRows()
    }
    band.forEachChild { position, x, y ->
        val row = slots[position]
        val layer = if (drawn) layers.layerOf(row = row) else row.layer?.graphics
        if (layer == null) {
            placeables[position].place(x = x, y = y)
        } else {
            placeables[position].placeWithLayer(x = x, y = y, layer = layer)
        }
    }
    if (drawn) layers.clearIdleLayers(scope = band.measure)
}
