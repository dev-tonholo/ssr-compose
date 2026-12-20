package dev.tonholo.ssrcompose.samples.server.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val BadgeSize = 52.dp
private val BadgeShape = RoundedCornerShape(size = 26.dp)
private val RatingShape = RoundedCornerShape(size = 16.dp)
private val RowGap = 14.dp
private val RatingPadding = 12.dp
private val RatingVerticalPadding = 6.dp
private val NameSize = 18.sp
private val RoleSize = 14.sp
private val InitialSize = 22.sp
private val RatingSize = 14.sp

/** The courier's round initial badge, name, role and rating. */
@Composable
internal fun CourierRow(name: String, rating: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(space = RowGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(size = BadgeSize).background(color = Accent, shape = BadgeShape),
            contentAlignment = Alignment.Center,
        ) {
            ShowcaseText(text = name.take(n = 1), size = InitialSize, weight = Bold, color = CardSurface)
        }
        Column(modifier = Modifier.weight(weight = 1f)) {
            ShowcaseText(text = name, size = NameSize, weight = Bold, color = Ink)
            ShowcaseText(text = "Your courier", size = RoleSize, weight = Regular, color = Muted)
        }
        Box(modifier = Modifier.background(color = CardSurface, shape = RatingShape)) {
            ShowcaseText(
                text = "$rating rating",
                size = RatingSize,
                weight = Medium,
                color = Ink,
                modifier = Modifier.padding(horizontal = RatingPadding, vertical = RatingVerticalPadding),
            )
        }
    }
}
