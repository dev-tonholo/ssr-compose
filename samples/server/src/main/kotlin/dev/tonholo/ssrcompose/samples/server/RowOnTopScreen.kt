package dev.tonholo.ssrcompose.samples.server

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.producer.LocalConsumer
import kotlin.time.Duration

private val RowOnTopPadding = 16.dp
private val RowOnTopSpacing = 4.dp

/** The [rowCount] newest rows, the newest first. Each tick adds a row on top and drops the last one. */
@Composable
internal fun RowOnTopScreen(
    rowCount: Int,
    period: Duration?,
    waitForTick: suspend (Duration) -> Unit,
    modifier: Modifier = Modifier,
) {
    val newestRow = remember { mutableIntStateOf(value = rowCount) }
    if (period != null) {
        TickerEffect(waitForTick = waitForTick, period = period, onTick = { newestRow.intValue++ })
    }
    val font = LocalConsumer.current.fonts.default
    Column(
        modifier = modifier.verticalScroll(state = rememberScrollState()).padding(all = RowOnTopPadding),
        verticalArrangement = Arrangement.spacedBy(space = RowOnTopSpacing),
    ) {
        for (index in newestRow.intValue downTo newestRow.intValue - rowCount + 1) {
            key(index) { CounterRow(index = index, font = font) }
        }
    }
}
