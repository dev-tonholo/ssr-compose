package dev.tonholo.ssrcompose.consumer.testing

import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.TextStyleSpec

private const val TEXT_NODE_ID = 2

/** A text in a box of [width] by [height] dp at the top-left corner. */
internal fun textBox(
    text: String,
    style: TextStyleSpec = plainStyle(),
    width: Float = ROOT_SIDE_DP,
    height: Float = ROOT_SIDE_DP,
) = DocumentNode.Text(id = TEXT_NODE_ID, x = 0f, y = 0f, width = width, height = height, text = text, style = style)
