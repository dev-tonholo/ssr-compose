package dev.tonholo.ssrcompose.samples.server.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.tonholo.ssrcompose.samples.server.delivery.DeliveryState
import dev.tonholo.ssrcompose.samples.server.delivery.DeliveryStatus

private val PillShape = RoundedCornerShape(size = 20.dp)
private val DotShape = RoundedCornerShape(size = 4.dp)
private val PillPadding = 12.dp
private val PillVerticalPadding = 6.dp
private val DotSize = 8.dp
private val DotGap = 8.dp
private val BlockSpacing = 6.dp
private val PillSize = 13.sp
private val EtaSize = 60.sp
private val EtaLineHeight = 66.sp
private val SentenceSize = 16.sp

/** The status pill, the large wait time and one sentence that matches the status. */
@Composable
internal fun StatusBlock(state: DeliveryState, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(space = BlockSpacing)) {
        StatusPill(status = state.status)
        ShowcaseText(text = state.headline(), size = EtaSize, weight = Bold, color = Ink, lineHeight = EtaLineHeight)
        ShowcaseText(text = state.sentence, size = SentenceSize, weight = Regular, color = Muted)
    }
}

@Composable
private fun StatusPill(status: DeliveryStatus, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .background(color = AccentTint, shape = PillShape)
            .padding(horizontal = PillPadding, vertical = PillVerticalPadding),
        horizontalArrangement = Arrangement.spacedBy(space = DotGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(size = DotSize).background(color = Accent, shape = DotShape))
        ShowcaseText(text = status.label, size = PillSize, weight = Medium, color = Accent)
    }
}

private fun DeliveryState.headline(): String = if (etaMinutes > 0) "$etaMinutes min" else "Arrived"
