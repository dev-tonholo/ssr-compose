package dev.tonholo.ssrcompose.producer.internal.reader

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.unit.Density
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.handshake.FontScaleCurve
import dev.tonholo.ssrcompose.producer.ConsumerFonts
import dev.tonholo.ssrcompose.producer.internal.switcher.SwitcherToken

/** The document id of the text inside the box of the clickable text [nodeId]. Ids of semantics nodes are positive. */
internal fun innerTextIdOf(nodeId: Int): Int = -nodeId

/**
 * Reads a text in [parent], at the place where the text itself is laid out. A text whose tap area is another
 * box becomes a [DocumentNode.Box] with the click and the semantics, and the text inside it.
 */
internal fun SemanticsNode.readTextNode(
    parent: NodeBox,
    fontScaleCurve: FontScaleCurve,
    density: Density,
    fonts: ConsumerFonts,
    switchers: Lazy<Map<SwitcherToken, SentSwitcher>>,
): DocumentNode {
    val click = readClick(switchers = switchers)
    val tapBox = ownBox()
    val textBox = layoutInfo.coordinates.toNodeBox()
    val needsBox = click != null && !textBox.sameAs(other = tapBox)
    val text = readText(
        placement = textBox.placedIn(parent = if (needsBox) tapBox else parent, density = density.density),
        fontScaleCurve = fontScaleCurve,
        density = density,
        fonts = fonts,
    )
    if (!needsBox) return text.copy(click = click)
    val placement = tapBox.placedIn(parent = parent, density = density.density)
    return documentValue {
        DocumentNode.Box(
            id = id,
            x = placement.x,
            y = placement.y,
            width = placement.width,
            height = placement.height,
            click = click,
            semantics = text.semantics,
            children = listOf(text.copy(id = innerTextIdOf(nodeId = id), semantics = null)),
        )
    }
}
