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

internal fun text(id: Int, label: String = "Text $id", click: Click? = null) = DocumentNode.Text(
    id = id,
    x = 0f,
    y = 0f,
    width = SIDE,
    height = SIDE,
    text = label,
    style = TextStyleSpec(size = 14f, weight = 400, color = DocumentColor(argb = 0xFF000000u)),
    click = click,
)

internal fun scroll(id: Int, children: List<DocumentNode> = emptyList()) = DocumentNode.Scroll(
    id = id,
    x = 0f,
    y = 0f,
    width = SIDE,
    height = SIDE,
    orientation = DocumentNode.Scroll.Orientation.Vertical,
    contentWidth = SIDE,
    contentHeight = SIDE,
    children = children,
)

internal fun documentOf(vararg children: DocumentNode) =
    ScreenDocument(root = box(id = ROOT_NODE_ID, children = children.toList()))

internal fun ScreenDocument.patched(patch: DocumentPatch): ScreenDocument =
    IndexedDocument.of(document = this).patched(patch = patch).indexed.document

internal fun inserting(parent: Int, vararg nodes: DocumentNode, at: Int = 0) = DocumentPatch(
    lists = listOf(ChildListPatch(parent = parent, splices = listOf(Splice(at = at, insert = nodes.toList())))),
)

internal fun removing(parent: Int, at: Int = 0, remove: Int = 1) = DocumentPatch(
    lists = listOf(ChildListPatch(parent = parent, splices = listOf(Splice(at = at, remove = remove)))),
)

/** The slot names of every component of a document, in the order the document has them. */
internal fun ScreenDocument.slotNames(): List<Pair<Int, List<String>>> {
    val names = mutableListOf<Pair<Int, List<String>>>()
    val pending = ArrayDeque<DocumentNode>(elements = listOf(root))
    while (pending.isNotEmpty()) {
        when (val node = pending.removeFirst()) {
            is DocumentNode.Text -> Unit
            is DocumentNode.Box -> pending.addAll(elements = node.children)
            is DocumentNode.Scroll -> pending.addAll(elements = node.children)
            is DocumentNode.Switcher -> node.variants.forEach { pending.addAll(elements = it) }
            is DocumentNode.Component -> {
                names += node.id to node.slots.keys.toList()
                node.slots.values.forEach { pending.addAll(elements = it.nodes) }
            }
        }
    }
    return names
}
