package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.NonSkippableComposable
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.core.document.DocumentNode

/**
 * Draws texts as [BasicText] prefixed with [tag] and boxes as another [PlacedNodes] drawn the same way, and notes the
 * id of each node it is asked to draw, so [drawn] is how many times a [PlacedNodes] asked for a child.
 * [Draw] is not skippable, so a call it skips would still be counted.
 */
internal class CountingDrawing(private val tag: String = "") : NodeDrawing {
    val drawn = mutableListOf<Int>()

    @Composable
    @NonSkippableComposable
    override fun Draw(node: DocumentNode) {
        drawn += node.id
        when (node) {
            is DocumentNode.Text -> NodeBox { BasicText(text = tag + node.text) }
            is DocumentNode.Box -> PlacedNodes(
                nodes = node.children,
                width = node.width,
                height = node.height,
                drawing = this,
            )
            else -> NodeBox {}
        }
    }
}

/** [count] texts, one under the other and [TEXT_ROW_SIDE] high, where those named in [changed] say something else. */
internal fun textNodes(count: Int, changed: Map<Int, String> = emptyMap()): List<DocumentNode> =
    List(size = count) { index -> textNode(index = index, y = index * TEXT_ROW_SIDE, text = changed[index]) }

internal fun textNode(index: Int, y: Float, text: String? = null) = DocumentNode.Text(
    id = textRowId(index = index),
    x = 0f,
    y = y,
    width = VIEWPORT_SIDE,
    height = TEXT_ROW_SIDE,
    text = text ?: textRowLabel(index = index),
    style = plainStyle(),
)
