package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument

/**
 * Draws [document] where the producer placed each node, and arranges nothing itself.
 *
 * @param fonts the font families its text is drawn with.
 * @param component draws an app component in its box.
 */
@Composable
internal fun DrawnDocument(
    document: ScreenDocument,
    fonts: DocumentFonts,
    modifier: Modifier = Modifier,
    scrollIndexes: ScrollIndexes? = null,
    component: @Composable (node: DocumentNode.Component) -> Unit,
) {
    val raising = rememberSwitcherRaising(document = document)
    CompositionLocalProvider(LocalSwitcherRaising provides raising) {
        DrawnNode(
            node = document.root,
            fonts = fonts,
            component = component,
            modifier = modifier,
            scrollIndexes = scrollIndexes,
        )
    }
}

@Composable
internal fun DrawnNode(
    node: DocumentNode,
    fonts: DocumentFonts,
    component: @Composable (node: DocumentNode.Component) -> Unit,
    modifier: Modifier = Modifier,
    scrollIndexes: ScrollIndexes? = null,
    insideScroll: Boolean = false,
) {
    val childrenInsideScroll = insideScroll || node is DocumentNode.Scroll
    val children = remember(fonts, component, scrollIndexes, childrenInsideScroll) {
        DrawnChildren(
            fonts = fonts,
            component = component,
            scrollIndexes = scrollIndexes,
            insideScroll = childrenInsideScroll,
        )
    }
    val raising = LocalSwitcherRaising.current
    when (node) {
        is DocumentNode.Box -> PlacedNodes(
            nodes = node.children,
            width = node.width,
            height = node.height,
            modifier = modifier
                .raisedBy(raising = raising, id = node.id)
                .decorated(decoration = node.decoration)
                .nodeSemantics(semantics = node.semantics)
                .nodeClick(click = node.click),
            drawing = children,
        )
        is DocumentNode.Text -> DrawnText(node = node, fonts = fonts, modifier = modifier)
        is DocumentNode.Scroll -> ScrolledNodes(
            node = node,
            scrollIndexes = scrollIndexes,
            modifier = modifier.raisedBy(raising = raising, id = node.id),
            drawing = children,
            insideScroll = insideScroll,
        )
        is DocumentNode.Switcher -> SwitcherNodes(
            node = node,
            modifier = modifier.raisedBy(raising = raising, id = node.id),
            drawing = children,
        )
        is DocumentNode.Component ->
            NodeBox(modifier = modifier.raisedBy(raising = raising, id = node.id)) { component(node) }
    }
}

/** A tappable text gives its semantics to the box that takes the tap, so a screen reader finds one node and not two. */
@Composable
private fun DrawnText(node: DocumentNode.Text, fonts: DocumentFonts, modifier: Modifier = Modifier) {
    if (node.click != null) {
        NodeBox(modifier = modifier.nodeSemantics(semantics = node.semantics).nodeClick(click = node.click)) {
            DocumentText(node = node, fonts = fonts)
        }
    } else {
        NodeBox(modifier = modifier) {
            DocumentText(node = node, fonts = fonts, modifier = Modifier.nodeSemantics(semantics = node.semantics))
        }
    }
}

private class DrawnChildren(
    private val fonts: DocumentFonts,
    private val component: @Composable (node: DocumentNode.Component) -> Unit,
    private val scrollIndexes: ScrollIndexes?,
    private val insideScroll: Boolean,
) : NodeDrawing {
    @Composable
    override fun Draw(node: DocumentNode) {
        DrawnNode(
            node = node,
            fonts = fonts,
            component = component,
            scrollIndexes = scrollIndexes,
            insideScroll = insideScroll,
        )
    }
}

/** Draws the variant of [node] that the user chose, or the selected one. */
@Composable
private fun SwitcherNodes(node: DocumentNode.Switcher, drawing: NodeDrawing, modifier: Modifier = Modifier) {
    val choices = LocalSwitcherChoices.current
    PlacedNodes(
        nodes = node.variants[choices?.variantOf(node = node) ?: node.selected],
        width = node.width,
        height = node.height,
        modifier = modifier,
        drawing = drawing,
    )
}

/** Draws the children of [node] in a scroll, and places only those near its viewport when it has an index. */
@Composable
private fun ScrolledNodes(
    node: DocumentNode.Scroll,
    scrollIndexes: ScrollIndexes?,
    drawing: NodeDrawing,
    modifier: Modifier,
    insideScroll: Boolean,
) {
    val index = scrollIndexes?.get(id = node.id)
    val state = rememberScrollState()
    val layers = if (index != null && !insideScroll) rememberRowLayers() else null
    PlacedNodes(
        nodes = node.children,
        width = node.contentWidth,
        height = node.contentHeight,
        modifier = modifier.scrolling(orientation = node.orientation, state = state),
        window = index?.let {
            ScrollWindow(state = state, orientation = node.orientation, index = it, layers = layers)
        },
        drawing = drawing,
    )
}

private fun Modifier.scrolling(orientation: DocumentNode.Scroll.Orientation, state: ScrollState): Modifier =
    when (orientation) {
        DocumentNode.Scroll.Orientation.Vertical -> verticalScroll(state = state)
        DocumentNode.Scroll.Orientation.Horizontal -> horizontalScroll(state = state)
    }
