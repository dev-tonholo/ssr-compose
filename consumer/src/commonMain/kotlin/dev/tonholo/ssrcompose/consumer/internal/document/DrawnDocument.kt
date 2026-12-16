package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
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
    DrawnNode(
        node = document.root,
        fonts = fonts,
        component = component,
        modifier = modifier,
        scrollIndexes = scrollIndexes,
    )
}

@Composable
internal fun DrawnNode(
    node: DocumentNode,
    fonts: DocumentFonts,
    component: @Composable (node: DocumentNode.Component) -> Unit,
    modifier: Modifier = Modifier,
    scrollIndexes: ScrollIndexes? = null,
) {
    val drawChild: @Composable (DocumentNode) -> Unit = { child ->
        DrawnNode(node = child, fonts = fonts, component = component, scrollIndexes = scrollIndexes)
    }
    when (node) {
        is DocumentNode.Box -> PlacedNodes(
            nodes = node.children,
            width = node.width,
            height = node.height,
            modifier = modifier
                .decorated(decoration = node.decoration)
                .nodeSemantics(semantics = node.semantics),
            content = drawChild,
        )
        is DocumentNode.Text -> NodeBox(modifier = modifier) {
            DocumentText(
                node = node,
                fonts = fonts,
                modifier = Modifier.nodeSemantics(semantics = node.semantics),
            )
        }
        is DocumentNode.Scroll -> ScrolledNodes(
            node = node,
            scrollIndexes = scrollIndexes,
            modifier = modifier,
            content = drawChild,
        )
        is DocumentNode.Switcher -> PlacedNodes(
            nodes = node.variants[node.selected],
            width = node.width,
            height = node.height,
            modifier = modifier,
            content = drawChild,
        )
        is DocumentNode.Component -> NodeBox(modifier = modifier) { component(node) }
    }
}

/** Draws the children of [node] in a scroll, and places only those near its viewport when it has an index. */
@Composable
private fun ScrolledNodes(
    node: DocumentNode.Scroll,
    scrollIndexes: ScrollIndexes?,
    modifier: Modifier,
    content: @Composable (node: DocumentNode) -> Unit,
) {
    val index = scrollIndexes?.get(id = node.id)
    val state = rememberScrollState()
    PlacedNodes(
        nodes = node.children,
        width = node.contentWidth,
        height = node.contentHeight,
        modifier = modifier.scrolling(orientation = node.orientation, state = state),
        window = index?.let { ScrollWindow(state = state, orientation = node.orientation, index = it) },
        content = content,
    )
}

private fun Modifier.scrolling(orientation: DocumentNode.Scroll.Orientation, state: ScrollState): Modifier =
    when (orientation) {
        DocumentNode.Scroll.Orientation.Vertical -> verticalScroll(state = state)
        DocumentNode.Scroll.Orientation.Horizontal -> horizontalScroll(state = state)
    }
