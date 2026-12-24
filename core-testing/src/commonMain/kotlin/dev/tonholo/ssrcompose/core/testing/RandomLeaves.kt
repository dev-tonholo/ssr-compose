package dev.tonholo.ssrcompose.core.testing

import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.SlotContent
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.core.document.TextStyleSpec
import kotlin.random.Random

private const val MAX_COORDINATE = 50
private const val TEXT_WIDTH_DP = 200f
private const val TICKER_WIDTH_DP = 80f
private const val FONT_SIZE_SP = 14f
private const val FONT_WEIGHT = 400
private const val LABELS = 100
private const val TICKS = 1_000L

internal fun Random.coordinate(): Float = nextInt(until = MAX_COORDINATE).toFloat()

internal fun Random.textNode(id: Int): DocumentNode.Text = DocumentNode.Text(
    id = id,
    x = coordinate(),
    y = coordinate(),
    width = TEXT_WIDTH_DP,
    height = ITEM_HEIGHT_DP,
    text = "Text ${nextInt(until = LABELS)}",
    style = TextStyleSpec(size = FONT_SIZE_SP, weight = FONT_WEIGHT, color = BLACK),
)

/** A component without slots. */
internal fun Random.tickerNode(id: Int): DocumentNode.Component = DocumentNode.Component(
    id = id,
    x = coordinate(),
    y = coordinate(),
    width = TICKER_WIDTH_DP,
    height = COMPONENT_HEIGHT_DP,
    maxWidth = SIDE_DP,
    maxHeight = null,
    name = "Ticker",
    values = mapOf("count" to DataValue.WholeNumber(value = nextLong(until = TICKS))),
    measured = nextBoolean(),
)

internal fun emptySlotContent(): SlotContent = SlotContent(
    width = SIDE_DP,
    height = COMPONENT_HEIGHT_DP,
    space = SlotSpace(maxWidth = SIDE_DP, maxHeight = null),
    nodes = emptyList(),
)
