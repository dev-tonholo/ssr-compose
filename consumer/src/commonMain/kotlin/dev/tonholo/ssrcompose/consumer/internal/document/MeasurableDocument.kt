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
 * constraints, and each side of every scroll's content as the side of a layout. Nodes that are not drawn count too.
 */
internal fun ScreenDocument.isMeasurableAt(density: Density): Boolean =
    root.depthFirst { node -> node.allChildren }.all { node -> density.canMeasure(node = node) }

private fun Density.canMeasure(node: DocumentNode): Boolean =
    canHold(width = node.width, height = node.height) &&
        (node !is DocumentNode.Scroll || canLayOut(side = node.contentWidth) && canLayOut(side = node.contentHeight))

private fun Density.canLayOut(side: Float): Boolean =
    !side.isNaN() && side.dp.roundToPx() <= MAX_LAYOUT_SIDE_PX

private fun Density.canHold(width: Float, height: Float): Boolean {
    val widthPx = width.dp.roundToPx()
    val heightPx = height.dp.roundToPx()
    val fitted = Constraints.fitPrioritizingWidth(
        minWidth = widthPx,
        maxWidth = widthPx,
        minHeight = heightPx,
        maxHeight = heightPx,
    )
    return fitted.minWidth == widthPx && fitted.maxWidth == widthPx &&
        fitted.minHeight == heightPx && fitted.maxHeight == heightPx
}

private val DocumentNode.allChildren: List<DocumentNode>
    get() = when (this) {
        is DocumentNode.Box -> children
        is DocumentNode.Text -> emptyList()
        is DocumentNode.Scroll -> children
        is DocumentNode.Switcher -> variants.flatten()
        is DocumentNode.Component -> slots.values.flatMap { slot -> slot.nodes }
    }
