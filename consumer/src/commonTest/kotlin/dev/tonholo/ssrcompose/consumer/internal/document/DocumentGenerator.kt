package dev.tonholo.ssrcompose.consumer.internal.document

import dev.tonholo.ssrcompose.consumer.testing.OPAQUE_BLACK
import dev.tonholo.ssrcompose.consumer.testing.ROOT_ID
import dev.tonholo.ssrcompose.consumer.testing.ROOT_SIDE_DP
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.Click
import dev.tonholo.ssrcompose.core.document.Decoration
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.core.message.ActionId
import kotlin.random.Random

private const val MAX_RANDOM_DEPTH = 4
private const val MAX_BRANCHES = 3
private const val ITEM_WIDTH_DP = 120f
private const val ITEM_HEIGHT_DP = 32f
private const val COMPONENT_HEIGHT_DP = 40f
private const val SCROLL_CONTENT_HEIGHT_DP = 2_000f
private const val ROWS_COUNT = 1_000
private const val NODES_SECTIONS = 20
private const val NODES_PER_SECTION = 5
private const val TICKER_WIDTH_DP = 80f
private const val TEXT_WIDTH_DP = 200f
private const val VARIANT_COUNT = 2

internal class DocumentGenerator(seed: Int) {
    private val random = Random(seed = seed)
    private var nextId = ROOT_ID + 1

    fun randomDocument(): ScreenDocument {
        nextId = ROOT_ID + 1
        val children = List(size = random.nextInt(from = 1, until = MAX_BRANCHES + 1)) { randomNode(depth = 1) }
        return ScreenDocument(root = box(id = ROOT_ID, height = ROOT_SIDE_DP, children = children))
    }

    private fun randomNode(depth: Int): DocumentNode {
        val id = nextId++
        if (depth >= MAX_RANDOM_DEPTH) {
            return if (random.nextBoolean()) text(id = id) else ticker(id = id, value = random.nextLong(until = 1_000L))
        }
        return when (random.nextInt(until = 5)) {
            0 -> box(
                id = id,
                x = randomCoord(),
                y = randomCoord(),
                width = ITEM_WIDTH_DP,
                height = ITEM_HEIGHT_DP,
                decoration = if (random.nextBoolean()) Decoration(background = OPAQUE_BLACK) else null,
                children = List(size = random.nextInt(until = MAX_BRANCHES)) { randomNode(depth = depth + 1) },
            )
            1 -> text(id = id, x = randomCoord(), y = randomCoord(), label = "Text ${random.nextInt(until = 100)}")
            2 -> scroll(
                id = id,
                y = randomCoord(),
                contentHeight = SCROLL_CONTENT_HEIGHT_DP,
                children = List(size = random.nextInt(until = MAX_BRANCHES)) { randomNode(depth = depth + 1) },
            )
            3 -> randomSwitcher(id = id, depth = depth)
            else -> randomComponent(id = id, depth = depth)
        }
    }

    private fun randomSwitcher(id: Int, depth: Int): DocumentNode.Switcher {
        val variants = List(size = VARIANT_COUNT) { listOf(randomNode(depth = depth + 1)) }
        val selected = random.nextInt(until = VARIANT_COUNT)
        val extent = variants[selected].first()
        return DocumentNode.Switcher(
            id = id,
            x = 0f,
            y = 0f,
            width = extent.x + extent.width,
            height = extent.y + extent.height,
            selected = selected,
            largestWidth = variants.flatten().maxOf { node -> node.x + node.width },
            largestHeight = variants.flatten().maxOf { node -> node.y + node.height },
            variants = variants,
        )
    }

    private fun randomComponent(id: Int, depth: Int): DocumentNode.Component {
        val slotNodes = List(size = random.nextInt(from = 1, until = MAX_BRANCHES)) { randomNode(depth = depth + 1) }
        val space = SlotSpace(minWidth = 0f, maxWidth = ROOT_SIDE_DP, minHeight = 0f, maxHeight = null)
        return DocumentNode.Component(
            id = id,
            x = randomCoord(),
            y = randomCoord(),
            width = ROOT_SIDE_DP,
            height = COMPONENT_HEIGHT_DP,
            maxWidth = ROOT_SIDE_DP,
            maxHeight = null,
            name = "Card",
            values = mapOf("title" to DataValue.Text(value = "Card ${random.nextInt(until = 50)}")),
            callbacks = mapOf("onClick" to ActionId(value = "act-$id")),
            slots = mapOf(
                "content" to SlotContent(
                    width = ROOT_SIDE_DP,
                    height = COMPONENT_HEIGHT_DP,
                    space = space,
                    nodes = slotNodes,
                ),
            ),
            measured = random.nextBoolean(),
        )
    }

    private fun randomCoord(): Float = random.nextInt(until = 50).toFloat()
}

internal fun rowsProbeDocument(tick: Long): ScreenDocument {
    var nextId = ROOT_ID + 1
    val children = buildList<DocumentNode> {
        add(element = ticker(id = nextId++, value = tick, measured = true))
        repeat(times = ROWS_COUNT) { index ->
            add(
                element = box(
                    id = nextId++,
                    y = (index + 1) * ITEM_HEIGHT_DP,
                    children = listOf(
                        text(id = nextId++, label = "Row ${index + 1}"),
                        ticker(id = nextId++, value = (index + 1).toLong(), measured = true),
                    ),
                ),
            )
        }
    }
    val scrollNode = scroll(id = nextId, contentHeight = (ROWS_COUNT + 1) * ITEM_HEIGHT_DP, children = children)
    return ScreenDocument(root = box(id = ROOT_ID, height = ROOT_SIDE_DP, children = listOf(scrollNode)))
}

internal fun nodesProbeDocument(tick: Long): ScreenDocument {
    var nextId = ROOT_ID + 1
    val topChildren = buildList<DocumentNode> {
        add(element = ticker(id = nextId++, value = tick, measured = true))
        repeat(times = NODES_SECTIONS) { section ->
            val sectionId = nextId++
            val items = buildList<DocumentNode> {
                add(element = ticker(id = nextId++, value = (section + 1).toLong(), measured = true))
                repeat(times = NODES_PER_SECTION) { row ->
                    add(
                        element = box(
                            id = nextId++,
                            y = row * ITEM_HEIGHT_DP,
                            children = listOf(
                                text(id = nextId++, label = "Item ${section + 1}.${row + 1}"),
                                text(id = nextId++, label = "value"),
                            ),
                        ),
                    )
                }
            }
            val sectionH = ITEM_HEIGHT_DP * NODES_PER_SECTION
            add(element = box(id = sectionId, y = section * ITEM_HEIGHT_DP, height = sectionH, children = items))
        }
    }
    val scrollNode = scroll(id = nextId, contentHeight = SCROLL_CONTENT_HEIGHT_DP, children = topChildren)
    return ScreenDocument(root = box(id = ROOT_ID, height = ROOT_SIDE_DP, children = listOf(scrollNode)))
}

internal fun homeProbeDocument(tick: Long): ScreenDocument {
    val switcherId = 4
    val switcher = DocumentNode.Switcher(
        id = switcherId,
        x = 0f,
        y = COMPONENT_HEIGHT_DP * 2,
        width = ROOT_SIDE_DP,
        height = COMPONENT_HEIGHT_DP,
        selected = 0,
        largestWidth = ROOT_SIDE_DP,
        largestHeight = COMPONENT_HEIGHT_DP,
        variants = listOf(listOf(text(id = 5, label = "Panel A")), listOf(text(id = 6, label = "Panel B"))),
    )
    return ScreenDocument(
        root = box(
            id = ROOT_ID,
            height = ROOT_SIDE_DP,
            children = listOf(
                ticker(id = 2, value = tick, measured = true),
                text(
                    id = 3,
                    y = COMPONENT_HEIGHT_DP,
                    label = "Toggle",
                    click = Click.Local(switcher = switcherId, variant = 1),
                ),
                switcher,
            ),
        ),
    )
}

private fun box(
    id: Int,
    x: Float = 0f,
    y: Float = 0f,
    width: Float = ROOT_SIDE_DP,
    height: Float = ITEM_HEIGHT_DP,
    decoration: Decoration? = null,
    children: List<DocumentNode> = emptyList(),
) = DocumentNode.Box(
    id = id,
    x = x,
    y = y,
    width = width,
    height = height,
    decoration = decoration,
    children = children,
)

private fun scroll(
    id: Int,
    y: Float = 0f,
    contentHeight: Float,
    children: List<DocumentNode>,
) = DocumentNode.Scroll(
    id = id,
    x = 0f,
    y = y,
    width = ROOT_SIDE_DP,
    height = ROOT_SIDE_DP,
    orientation = DocumentNode.Scroll.Orientation.Vertical,
    contentWidth = ROOT_SIDE_DP,
    contentHeight = contentHeight,
    children = children,
)

private fun ticker(id: Int, value: Long, measured: Boolean = false) = DocumentNode.Component(
    id = id,
    x = 0f,
    y = 0f,
    width = TICKER_WIDTH_DP,
    height = COMPONENT_HEIGHT_DP,
    maxWidth = ROOT_SIDE_DP,
    maxHeight = null,
    name = "Ticker",
    values = mapOf("count" to DataValue.WholeNumber(value = value)),
    measured = measured,
)

private fun text(
    id: Int,
    x: Float = 0f,
    y: Float = 0f,
    label: String = "Text $id",
    click: Click? = null,
) = DocumentNode.Text(
    id = id,
    x = x,
    y = y,
    width = TEXT_WIDTH_DP,
    height = ITEM_HEIGHT_DP,
    text = label,
    style = plainStyle(),
    click = click,
)
