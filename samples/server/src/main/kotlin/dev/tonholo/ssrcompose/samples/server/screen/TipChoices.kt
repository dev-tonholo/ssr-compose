package dev.tonholo.ssrcompose.samples.server.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.collections.immutable.persistentListOf

private val TipAmountsInDollars = persistentListOf(2, 3, 5)
private val PillShape = RoundedCornerShape(size = 16.dp)
private val SectionGap = 10.dp
private val PillGap = 10.dp
private val PillHorizontalPadding = 12.dp
private val PillVerticalPadding = 6.dp
private val HeadingSize = 16.sp
private val AmountSize = 14.sp
private val ThanksSize = 14.sp

/**
 * The tips the customer can add for the courier, and the thanks for the chosen one.
 *
 * [onSelectedTipChange] gets the tapped amount, or null when the chosen one is tapped again.
 */
@Composable
internal fun TipChoices(
    courierName: String,
    selectedTip: Int?,
    onSelectedTipChange: (Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(space = SectionGap)) {
        ShowcaseText(text = "Add a tip for $courierName", size = HeadingSize, weight = Bold, color = Ink)
        Row(horizontalArrangement = Arrangement.spacedBy(space = PillGap)) {
            TipAmountsInDollars.forEach { amount ->
                val selected = amount == selectedTip
                TipPill(
                    amount = amount,
                    selected = selected,
                    onClick = { onSelectedTipChange(amount.takeUnless { selected }) },
                )
            }
        }
        if (selectedTip != null) {
            ShowcaseText(
                text = "Thanks! $$selectedTip tip added for $courierName",
                size = ThanksSize,
                weight = Regular,
                color = Muted,
            )
        }
    }
}

@Composable
private fun TipPill(amount: Int, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val selection = if (selected) "selected" else "not selected"
    Box(
        modifier = modifier
            .selectable(selected = selected, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "$$amount tip, $selection" }
            .background(color = if (selected) Accent else CardSurface, shape = PillShape),
    ) {
        ShowcaseText(
            text = "$$amount",
            size = AmountSize,
            weight = Medium,
            color = if (selected) CardSurface else Ink,
            modifier = Modifier.padding(horizontal = PillHorizontalPadding, vertical = PillVerticalPadding),
        )
    }
}
