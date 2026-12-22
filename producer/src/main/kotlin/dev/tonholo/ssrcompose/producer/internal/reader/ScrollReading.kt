package dev.tonholo.ssrcompose.producer.internal.reader

import androidx.compose.foundation.ScrollState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.unit.toSize
import dev.tonholo.ssrcompose.core.document.DocumentNode

private const val STATE_PROPERTY = "state"
private const val VERTICAL_PROPERTY = "isVertical"

/** Whether this `scroll` modifier scrolls vertically. */
internal fun InspectedModifier.isVerticalScroll(): Boolean = property(VERTICAL_PROPERTY) as Boolean

/**
 * The box that the children of this `scroll` modifier of [node] are placed in. A content longer than the viewport
 * starts at its own start, wherever the scroll position and the layout direction have placed it. On the other
 * axis, and for a shorter content, it is the viewport.
 */
internal fun InspectedModifier.contentBox(node: SemanticsNode): NodeBox {
    val content = generateSequence(node.layoutInfo.coordinates) { inner -> inner.parentCoordinates }
        .first { inner -> inner.parentCoordinates === coordinates }
    val vertical = isVerticalScroll()
    val longer = if (vertical) {
        content.size.height > coordinates.size.height
    } else {
        content.size.width > coordinates.size.width
    }
    val start = if (longer) coordinates.localPositionOf(content, Offset.Zero) else Offset.Zero
    return NodeBox(
        coordinates = coordinates,
        origin = if (vertical) Offset(x = 0f, y = start.y) else Offset(x = start.x, y = 0f),
        size = content.size.toSize(),
    )
}

/**
 * Reads a `verticalScroll` or `horizontalScroll` container at [placement], holding [children]. Its content is
 * its own size plus how far it can scroll.
 */
internal fun InspectedModifier.readScroll(
    id: Int,
    placement: Placement,
    density: Float,
    children: List<DocumentNode>,
): DocumentNode.Scroll {
    val scrollRange = (property(STATE_PROPERTY) as ScrollState).maxValue / density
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
            contentWidth = placement.width + if (vertical) 0f else scrollRange,
            contentHeight = placement.height + if (vertical) scrollRange else 0f,
            children = children,
        )
    }
}
