package dev.tonholo.ssrcompose.consumer.testing

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp

private const val CARD_WIDTH_DP = 100f
private const val CARD_HEIGHT_DP = 40f
internal const val FIRST_SLOT_DP = 50f
internal const val SECOND_SLOT_DP = 60f

/** A card of [height] that composes [slots] and measures only the one at [measured], under a width of its own. */
@Composable
internal fun SlotCard(
    slots: List<@Composable () -> Unit>,
    measured: Int,
    modifier: Modifier = Modifier,
    height: Float = CARD_HEIGHT_DP,
) {
    Layout(contents = slots, modifier = modifier) { measurables, _ ->
        val slotWidth = if (measured == 0) FIRST_SLOT_DP else SECOND_SLOT_DP
        val constraints = Constraints(maxWidth = slotWidth.dp.roundToPx())
        val placeables = measurables[measured].map { child -> child.measure(constraints = constraints) }
        layout(width = CARD_WIDTH_DP.dp.roundToPx(), height = height.dp.roundToPx()) {
            placeables.forEach { placeable -> placeable.place(x = 0, y = 0) }
        }
    }
}
