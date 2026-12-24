package dev.tonholo.ssrcompose.core.testing

import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.Decoration
import dev.tonholo.ssrcompose.core.document.DocumentColor
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.message.ActionId
import kotlin.random.Random

internal const val SIDE_DP = 400f
internal const val LARGEST_DP = 100_000f
internal val BLACK = DocumentColor(argb = 0xFF000000u)

private const val ROOT_NODE_ID = 1
private const val MAX_RANDOM_DEPTH = 4
private const val MAX_BRANCHES = 3
private const val ITEM_WIDTH_DP = 120f
internal const val ITEM_HEIGHT_DP = 32f
internal const val COMPONENT_HEIGHT_DP = 40f
private const val SCROLL_CONTENT_HEIGHT_DP = 2_000f
private const val MIN_VARIANTS = 2
private const val MAX_VARIANTS = 3
private const val TITLES = 50
private val SLOT_NAMES = listOf("header", "content", "footer")

private enum class NodeKind {
    Box,
    Text,
    Scroll,
    Switcher,
    Component,
}

/** New random nodes, each with an id no node made or continued after has. */
internal class RandomNodes(private val random: Random) {
    private var nextId = ROOT_NODE_ID + 1
    private val clicks = RandomClicks(random = random)

    fun document(): ScreenDocument {
        nextId = ROOT_NODE_ID + 1
        clicks.forgetSwitchers()
        val children = List(size = random.nextInt(from = 1, until = MAX_BRANCHES + 1)) { node(depth = 1) }
        val root = DocumentNode.Box(id = ROOT_NODE_ID, x = 0f, y = 0f, width = SIDE_DP, height = SIDE_DP)
        return ScreenDocument(root = root.copy(children = children))
    }

    fun continueAfter(id: Int) {
        nextId = id + 1
    }

    fun node(depth: Int): DocumentNode {
        val id = nextId++
        if (depth >= MAX_RANDOM_DEPTH) return leaf(id = id)
        return when (NodeKind.entries.random(random = random)) {
            NodeKind.Box -> box(id = id, depth = depth)
            NodeKind.Text -> text(id = id)
            NodeKind.Scroll -> scroll(id = id, depth = depth)
            NodeKind.Switcher -> switcher(id = id, depth = depth)
            NodeKind.Component -> component(id = id, depth = depth)
        }
    }

    /** A node without children, of another kind than [old] and with its id. */
    fun otherKind(old: DocumentNode): DocumentNode =
        if (old is DocumentNode.Text) random.tickerNode(id = old.id) else random.textNode(id = old.id)

    private fun children(depth: Int, atLeast: Int = 0): List<DocumentNode> =
        List(size = random.nextInt(from = atLeast, until = MAX_BRANCHES)) { node(depth = depth + 1) }

    private fun leaf(id: Int): DocumentNode =
        if (random.nextBoolean()) text(id = id) else random.tickerNode(id = id)

    private fun text(id: Int) = random.textNode(id = id).copy(click = clicks.click(id = id))

    private fun box(id: Int, depth: Int) = DocumentNode.Box(
        id = id,
        x = random.coordinate(),
        y = random.coordinate(),
        width = ITEM_WIDTH_DP,
        height = ITEM_HEIGHT_DP,
        decoration = if (random.nextBoolean()) Decoration(background = BLACK) else null,
        click = clicks.click(id = id),
        children = children(depth = depth),
    )

    private fun scroll(id: Int, depth: Int) = DocumentNode.Scroll(
        id = id,
        x = 0f,
        y = random.coordinate(),
        width = SIDE_DP,
        height = SIDE_DP,
        orientation = DocumentNode.Scroll.Orientation.Vertical,
        contentWidth = SIDE_DP,
        contentHeight = SCROLL_CONTENT_HEIGHT_DP,
        children = children(depth = depth),
    )

    private fun switcher(id: Int, depth: Int): DocumentNode.Switcher {
        val count = random.nextInt(from = MIN_VARIANTS, until = MAX_VARIANTS + 1)
        val variants = List(size = count) { listOf(node(depth = depth + 1)) }
        clicks.switcherMade(id = id, variants = count)
        return DocumentNode.Switcher(
            id = id,
            x = 0f,
            y = 0f,
            width = ITEM_WIDTH_DP,
            height = ITEM_HEIGHT_DP,
            selected = random.nextInt(until = count),
            largestWidth = LARGEST_DP,
            largestHeight = LARGEST_DP,
            variants = variants,
        )
    }

    private fun component(id: Int, depth: Int): DocumentNode.Component {
        val names = SLOT_NAMES.shuffled(random = random).take(n = random.nextInt(from = 1, until = SLOT_NAMES.size + 1))
        return random.tickerNode(id = id).copy(
            width = SIDE_DP,
            name = "Card",
            values = mapOf("title" to DataValue.Text(value = "Card ${random.nextInt(until = TITLES)}")),
            callbacks = mapOf("onClick" to ActionId(value = "act-$id")),
            slots = names.associateWith { emptySlotContent().copy(nodes = children(depth = depth, atLeast = 1)) },
        )
    }
}
