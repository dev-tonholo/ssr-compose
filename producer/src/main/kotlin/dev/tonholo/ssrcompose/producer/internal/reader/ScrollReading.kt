package dev.tonholo.ssrcompose.producer.internal.reader

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
import dev.tonholo.ssrcompose.core.document.DocumentNode

private const val VERTICAL_PROPERTY = "isVertical"

/** Whether this `scroll` modifier scrolls vertically. */
internal fun InspectedModifier.isVerticalScroll(): Boolean = property(VERTICAL_PROPERTY) as Boolean

/**
 * The box that the children of this `scroll` modifier of [node] are placed in. Its size is the size of this
 * container's content, never less than the viewport. A content longer than the viewport starts at its own start,
 * wherever the scroll position and the layout direction have placed it. On the other axis, and for a shorter
 * content, the box starts where the viewport does.
 */
internal fun InspectedModifier.contentBox(node: SemanticsNode): NodeBox {
    val content = generateSequence(node.layoutInfo.coordinates) { inner -> inner.parentCoordinates }
        .first { inner -> inner.parentCoordinates === coordinates }
    val viewport = coordinates.size
    val vertical = isVerticalScroll()
    val size = if (vertical) {
        IntSize(width = viewport.width, height = maxOf(viewport.height, content.size.height))
    } else {
        IntSize(width = maxOf(viewport.width, content.size.width), height = viewport.height)
    }
    val start = if (size != viewport) coordinates.localPositionOf(content, Offset.Zero) else Offset.Zero
    return NodeBox(
        coordinates = coordinates,
        origin = if (vertical) Offset(x = 0f, y = start.y) else Offset(x = start.x, y = 0f),
        size = size.toSize(),
    )
}

/** Reads a `verticalScroll` or `horizontalScroll` container at [placement], holding [children] in [content]. */
internal fun InspectedModifier.readScroll(
    id: Int,
    placement: Placement,
    content: NodeBox,
    density: Float,
    children: List<DocumentNode>,
): DocumentNode.Scroll {
    val vertical = isVerticalScroll()
    return documentValue {
        DocumentNode.Scroll(
            id = id,
            x = placement.x,
            y = placement.y,
            width = placement.width,
            height = placement.height,
            orientation = if (vertical) DocumentNode.Scroll.Orientation.Vertical else
                DocumentNode.Scroll.Orientation.Horizontal,
            contentWidth = content.size.width / density,
            contentHeight = content.size.height / density,
            children = children,
        )
    }
}
