package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.foundation.ScrollState
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEachIndexed
import dev.tonholo.ssrcompose.core.document.DocumentNode

/** How many viewports before and after what is visible a child of a scroll is still placed. */
internal const val NEAR_VIEWPORTS = 1

/** Where a scroll is and where its children are, which is all it takes to place only the children near it. */
internal class ScrollWindow(
    val state: ScrollState,
    val orientation: DocumentNode.Scroll.Orientation,
    val index: ScrollIndex,
)

/**
 * Places each child of [boxes] in [placeables] at its own x and y while its own box meets the band from
 * [NEAR_VIEWPORTS] viewports before what [window] shows to [NEAR_VIEWPORTS] after it, and no other child.
 * The scroll offset is read here, so a scroll step runs this and nothing else.
 *
 * @param contentWidth the width in px of the layout that holds the children.
 */
internal fun Placeable.PlacementScope.placeNear(
    window: ScrollWindow,
    measure: MeasureScope,
    placeables: List<Placeable>,
    boxes: PlacedBoxes,
    contentWidth: Int,
) {
    val horizontal = window.orientation == DocumentNode.Scroll.Orientation.Horizontal
    val viewport = window.state.viewportSize
    val mirrored = horizontal && measure.layoutDirection == LayoutDirection.Rtl
    val visibleStart = if (mirrored) contentWidth - viewport - window.state.value else window.state.value
    val bandStart = visibleStart - NEAR_VIEWPORTS * viewport
    val bandEnd = visibleStart + viewport + NEAR_VIEWPORTS * viewport
    val index = window.index
    val firstChild = if (index.ordered) index.firstEndingAfter(position = (bandStart - 1) / measure.density) else 0
    val bandEndDp = (bandEnd + 1) / measure.density
    var position = firstChild
    while (position < placeables.size) {
        if (index.ordered && index.startOf(child = position) >= bandEndDp) break
        with(measure) {
            val x = boxes.x[position].dp.roundToPx()
            val y = boxes.y[position].dp.roundToPx()
            val start = if (horizontal) x else y
            val length = if (horizontal) boxes.width[position] else boxes.height[position]
            val end = start + length.dp.roundToPx()
            if (end > bandStart && start < bandEnd) placeables[position].place(x = x, y = y)
        }
        position++
    }
}
