package dev.tonholo.ssrcompose.core.document

internal const val ROOT_NODE_ID = 1
internal const val SIDE = 100f

internal fun box(
    id: Int,
    y: Float = 0f,
    children: List<DocumentNode> = emptyList(),
) = DocumentNode.Box(id = id, x = 0f, y = y, width = SIDE, height = SIDE, children = children)

internal fun component(
    id: Int,
    slots: Map<String, SlotContent> = emptyMap(),
) = DocumentNode.Component(
    id = id,
    x = 0f,
    y = 0f,
    width = SIDE,
    height = SIDE,
    maxWidth = null,
    maxHeight = null,
    name = "Card",
    slots = slots,
)

internal fun switcher(id: Int, variants: List<List<DocumentNode>>) = DocumentNode.Switcher(
    id = id,
    x = 0f,
    y = 0f,
    width = SIDE,
    height = SIDE,
    selected = 0,
    largestWidth = SIDE,
    largestHeight = SIDE,
    variants = variants,
)

internal fun slot(nodes: List<DocumentNode> = emptyList()) = SlotContent(width = SIDE, height = SIDE, nodes = nodes)

internal fun documentOf(vararg children: DocumentNode) =
    ScreenDocument(root = box(id = ROOT_NODE_ID, children = children.toList()))
