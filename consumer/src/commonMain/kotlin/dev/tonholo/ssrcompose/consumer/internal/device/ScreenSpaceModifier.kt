package dev.tonholo.ssrcompose.consumer.internal.device

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize

/**
 * Records in [space] the space the constraints give what follows it, while [loading]. An unbounded side is recorded as
 * the side of [windowSize], which is in pixels. Only the real measure records: a lookahead measure, which plans a
 * target, and an intrinsic query never do.
 *
 * While [loading], the screen shows nothing, so each intrinsic query is answered with at least the window's size on
 * that axis. A parent that sizes the screen by its intrinsic size then gives it the room it has, which the parent's
 * constraints still cap, and the screen opens with that room. A parent that gives no room still gives none.
 * Once the screen shows something, intrinsic queries pass through unchanged.
 */
internal fun Modifier.recordingSpace(space: MeasuredScreenSpace, windowSize: IntSize, loading: Boolean): Modifier =
    this then ScreenSpaceElement(space = space, windowSize = windowSize, loading = loading)

private data class ScreenSpaceElement(
    private val space: MeasuredScreenSpace,
    private val windowSize: IntSize,
    private val loading: Boolean,
) : ModifierNodeElement<ScreenSpaceNode>() {
    override fun create(): ScreenSpaceNode = ScreenSpaceNode(space = space, windowSize = windowSize, loading = loading)

    override fun update(node: ScreenSpaceNode) {
        node.space = space
        node.windowSize = windowSize
        node.loading = loading
    }
}

private class ScreenSpaceNode(
    var space: MeasuredScreenSpace,
    var windowSize: IntSize,
    var loading: Boolean,
) : Modifier.Node(), LayoutModifierNode {
    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else windowSize.width
        val height = if (constraints.hasBoundedHeight) constraints.maxHeight else windowSize.height
        if (!isLookingAhead) {
            space.record(width = width.toDp().value, height = height.toDp().value, loading = loading)
        }
        val placeable = measurable.measure(constraints = constraints)
        return layout(width = placeable.width, height = placeable.height) { placeable.place(x = 0, y = 0) }
    }

    private fun widthOf(child: Int): Int = if (loading) maxOf(child, windowSize.width) else child

    private fun heightOf(child: Int): Int = if (loading) maxOf(child, windowSize.height) else child

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int): Int =
        widthOf(child = measurable.minIntrinsicWidth(height = height))

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int): Int =
        widthOf(child = measurable.maxIntrinsicWidth(height = height))

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int): Int =
        heightOf(child = measurable.minIntrinsicHeight(width = width))

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int): Int =
        heightOf(child = measurable.maxIntrinsicHeight(width = width))
}
