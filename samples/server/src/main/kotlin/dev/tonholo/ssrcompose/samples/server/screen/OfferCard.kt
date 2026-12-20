package dev.tonholo.ssrcompose.samples.server.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val OfferShape = RoundedCornerShape(size = 24.dp)
private val TagShape = RoundedCornerShape(size = 12.dp)
private val OfferPadding = 22.dp
private val TagPadding = 10.dp
private val TagVerticalPadding = 4.dp
private val OfferSpacing = 8.dp
private val OfferTitleSize = 21.sp
private val OfferBodySize = 14.sp
private val TagSize = 11.sp

/** A solid accent card with a short offer. */
@Composable
internal fun OfferCard(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(color = Accent, shape = OfferShape)
            .padding(all = OfferPadding),
        verticalArrangement = Arrangement.spacedBy(space = OfferSpacing),
    ) {
        Box(modifier = Modifier.background(color = Highlight, shape = TagShape)) {
            ShowcaseText(
                text = "ONLY THIS WEEK",
                size = TagSize,
                weight = Bold,
                color = Ink,
                modifier = Modifier.padding(horizontal = TagPadding, vertical = TagVerticalPadding),
            )
        }
        ShowcaseText(
            text = "Free delivery on your next order",
            size = OfferTitleSize,
            weight = Bold,
            color = CardSurface,
        )
        ShowcaseText(
            text = "Order again within 24 hours and we cover the fee.",
            size = OfferBodySize,
            weight = Regular,
            color = AccentTint,
        )
    }
}
