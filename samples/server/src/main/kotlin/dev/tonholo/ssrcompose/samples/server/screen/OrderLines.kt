package dev.tonholo.ssrcompose.samples.server.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.tonholo.ssrcompose.samples.server.delivery.OrderLine
import dev.tonholo.ssrcompose.samples.server.delivery.OrderSummary
import dev.tonholo.ssrcompose.samples.server.delivery.asDollars

private val LineSpacing = 12.dp
private val QuantityWidth = 32.dp
private val LineSize = 15.sp
private val TotalSize = 17.sp
private val DividerHeight = 1.dp
private val DividerSpacing = 2.dp

/** The content of the order card: each line, a divider and the total. */
@Composable
internal fun OrderLines(order: OrderSummary, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(space = LineSpacing)) {
        order.lines.forEach { line -> OrderLineRow(line = line) }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = DividerSpacing)
                .height(height = DividerHeight)
                .background(color = Hairline),
        )
        Row(modifier = Modifier.fillMaxWidth()) {
            ShowcaseText(
                text = "Total",
                size = TotalSize,
                weight = Bold,
                color = Ink,
                modifier = Modifier.weight(weight = 1f),
            )
            ShowcaseText(text = order.totalCents.asDollars(), size = TotalSize, weight = Bold, color = Ink)
        }
    }
}

@Composable
private fun OrderLineRow(line: OrderLine, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth()) {
        ShowcaseText(
            text = "${line.quantity}x",
            size = LineSize,
            weight = Medium,
            color = Muted,
            modifier = Modifier.width(width = QuantityWidth),
        )
        ShowcaseText(
            text = line.name,
            size = LineSize,
            weight = Regular,
            color = Ink,
            modifier = Modifier.weight(weight = 1f),
        )
        ShowcaseText(text = line.priceCents.asDollars(), size = LineSize, weight = Medium, color = Ink)
    }
}
