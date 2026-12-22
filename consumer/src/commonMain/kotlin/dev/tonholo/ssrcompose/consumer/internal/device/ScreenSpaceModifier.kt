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
 * Records in [space] the space the constraints give what follows it, while [content] is loading or a document. An
 * unbounded side is recorded as the side of [windowSize], which is in pixels. Only the real measure records: a
 * lookahead measure, which plans a target, and an intrinsic query never do.
 *
 * While loading, the screen shows nothing, so each intrinsic query is answered with at least the window's size on
 * that axis. A parent that sizes the screen by its intrinsic size then gives it the room it has, which the parent's
 * constraints still cap, and the screen opens with that room. A parent that gives no room still gives none.
 * While a document shows, each query answers with the window's size and leaves the document out, so the room the
 * parent gives never depends on the document. While a problem shows, the queries pass through.
 */
internal fun Modifier.recordingSpace(
    space: MeasuredScreenSpace,
    windowSize: IntSize,
    content: ShownContent,
): Modifier = this then ScreenSpaceElement(space = space, windowSize = windowSize, content = content)

private data class ScreenSpaceElement(
    private val space: MeasuredScreenSpace,
    private val windowSize: IntSize,
    private val content: ShownContent,
) : ModifierNodeElement<ScreenSpaceNode>() {
    override fun create(): ScreenSpaceNode = ScreenSpaceNode(space = space, windowSize = windowSize, content = content)

    override fun update(node: ScreenSpaceNode) {
        node.space = space
        node.windowSize = windowSize
        node.content = content
    }
}

private class ScreenSpaceNode(
    var space: MeasuredScreenSpace,
    var windowSize: IntSize,
    var content: ShownContent,
) : Modifier.Node(), LayoutModifierNode {
    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else windowSize.width
        val height = if (constraints.hasBoundedHeight) constraints.maxHeight else windowSize.height
        if (!isLookingAhead) {
            space.record(width = width.toDp().value, height = height.toDp().value, content = content)
        }
        val placeable = measurable.measure(constraints = constraints)
        return layout(width = placeable.width, height = placeable.height) { placeable.place(x = 0, y = 0) }
    }

    private inline fun sideOf(window: Int, child: () -> Int): Int = when (content) {
        ShownContent.Loading -> maxOf(child(), window)
        ShownContent.Document -> window
        ShownContent.Problem -> child()
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int): Int =
        sideOf(window = windowSize.width) { measurable.minIntrinsicWidth(height = height) }

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int): Int =
        sideOf(window = windowSize.width) { measurable.maxIntrinsicWidth(height = height) }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int): Int =
        sideOf(window = windowSize.height) { measurable.minIntrinsicHeight(width = width) }

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int): Int =
        sideOf(window = windowSize.height) { measurable.maxIntrinsicHeight(width = width) }
}
