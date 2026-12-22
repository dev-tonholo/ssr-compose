package dev.tonholo.ssrcompose.consumer.testing

import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.SlotContent

private const val TEXT_WIDTH_DP = 300f
private const val TEXT_HEIGHT_DP = 24f
private const val SLOT = "content"

fun textNode(id: Int, family: String?, text: String = "Text $id") = DocumentNode.Text(
    id = id,
    x = 0f,
    y = 0f,
    width = TEXT_WIDTH_DP,
    height = TEXT_HEIGHT_DP,
    text = text,
    style = plainStyle(family = family),
)

fun DocumentNode.Component.withSlot(vararg nodes: DocumentNode) = copy(
    slots = mapOf(SLOT to SlotContent(width = width, height = height, nodes = nodes.toList())),
)

/** A switcher that shows the first of its two variants. */
fun switcherNode(id: Int, shown: DocumentNode, hidden: DocumentNode) = DocumentNode.Switcher(
    id = id,
    x = 0f,
    y = 0f,
    width = ROOT_SIDE_DP,
    height = ROOT_SIDE_DP,
    selected = 0,
    largestWidth = ROOT_SIDE_DP,
    largestHeight = ROOT_SIDE_DP,
    variants = listOf(listOf(shown), listOf(hidden)),
)
