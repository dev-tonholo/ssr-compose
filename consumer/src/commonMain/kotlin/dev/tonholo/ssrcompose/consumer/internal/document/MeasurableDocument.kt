package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument

/** The largest width or height, in px, that `MeasureScope.layout` accepts. Compose keeps its own constant private. */
private const val MAX_LAYOUT_SIDE_PX = (1 shl 24) - 1

/**
 * Whether Compose can hold, in px at [density], the sizes of this document: the width and height of every node as fixed
 * constraints, each side of every scroll's content as the side of a layout, and every component's constraints and slot
 * sizes. Nodes that are not drawn count too.
 */
internal fun ScreenDocument.isMeasurableAt(density: Density): Boolean =
    root.depthFirst { node -> node.allChildren }.all { node -> density.canMeasure(node = node) }

/**
 * Builds [Constraints] in pixels from [node]'s minimum and maximum bounds, or returns null when Compose cannot hold
 * them at this density.
 */
internal fun Density.componentConstraintsOrNull(node: DocumentNode.Component): Constraints? {
    val maxWidthPx = maxBoundPx(boundDp = node.maxWidth)
    val maxHeightPx = maxBoundPx(boundDp = node.maxHeight)
    if (maxWidthPx == null || maxHeightPx == null) return null
    return fitBounds(
        minWidthPx = node.minWidth.dp.roundToPx(),
        maxWidthPx = maxWidthPx,
        minHeightPx = node.minHeight.dp.roundToPx(),
        maxHeightPx = maxHeightPx,
    )
}

internal fun Density.canMeasure(node: DocumentNode): Boolean =
    canHold(width = node.width, height = node.height) && when (node) {
        is DocumentNode.Scroll -> canLayOut(side = node.contentWidth) && canLayOut(side = node.contentHeight)
        is DocumentNode.Component -> canHoldComponent(node = node)
        is DocumentNode.Box, is DocumentNode.Text, is DocumentNode.Switcher -> true
    }

private fun Density.canHoldComponent(node: DocumentNode.Component): Boolean =
    componentConstraintsOrNull(node = node) != null &&
        node.slots.values.all { slot -> canHold(width = slot.width, height = slot.height) }

private fun Density.maxBoundPx(boundDp: Float?): Int? {
    if (boundDp == null) return Constraints.Infinity
    return boundDp.dp.roundToPx().takeIf { px -> px != Constraints.Infinity }
}

private fun Density.canLayOut(side: Float): Boolean =
    !side.isNaN() && side.dp.roundToPx() <= MAX_LAYOUT_SIDE_PX

private fun Density.canHold(width: Float, height: Float): Boolean {
    val widthPx = width.dp.roundToPx()
    val heightPx = height.dp.roundToPx()
    return fitBounds(
        minWidthPx = widthPx,
        maxWidthPx = widthPx,
        minHeightPx = heightPx,
        maxHeightPx = heightPx,
    ) != null
}

private fun fitBounds(minWidthPx: Int, maxWidthPx: Int, minHeightPx: Int, maxHeightPx: Int): Constraints? {
    val fitted = Constraints.fitPrioritizingWidth(
        minWidth = minWidthPx,
        maxWidth = maxWidthPx,
        minHeight = minHeightPx,
        maxHeight = maxHeightPx,
    )
    val matches = fitted.minWidth == minWidthPx &&
        fitted.maxWidth == maxWidthPx &&
        fitted.minHeight == minHeightPx &&
        fitted.maxHeight == maxHeightPx
    return fitted.takeIf { matches }
}

internal val DocumentNode.allChildren: List<DocumentNode>
    get() = when (this) {
        is DocumentNode.Box -> children
        is DocumentNode.Text -> emptyList()
        is DocumentNode.Scroll -> children
        is DocumentNode.Switcher -> variants.flatten()
        is DocumentNode.Component -> slots.values.flatMap { slot -> slot.nodes }
    }
