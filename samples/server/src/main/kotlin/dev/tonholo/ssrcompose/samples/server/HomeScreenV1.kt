package dev.tonholo.ssrcompose.samples.server

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.tonholo.ssrcompose.producer.LocalConsumer
import dev.tonholo.ssrcompose.samples.server.bridge.v1.ExpandablePanel
import dev.tonholo.ssrcompose.samples.server.bridge.v1.Ticker
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private const val COUNT_INCREMENT = 1L
private val TickPeriod = 3.seconds
private val ScreenPadding = 16.dp
private val ItemSpacing = 12.dp
private val TitleSize = 24.sp

/** Shows server text around the version 1 app components. */
@Composable
internal fun HomeScreenV1(
    modifier: Modifier = Modifier,
    waitForTick: suspend (Duration) -> Unit = { delay(it) },
    period: Duration = TickPeriod,
    nextCount: (previous: Long) -> Long = { it + COUNT_INCREMENT },
) {
    val count = remember { mutableLongStateOf(value = 0L) }
    TickerEffect(waitForTick = waitForTick, period = period, onTick = { count.longValue = nextCount(count.longValue) })

    val font = LocalConsumer.current.fonts.default
    Column(
        modifier = modifier.padding(all = ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(space = ItemSpacing),
    ) {
        BasicText(text = "Sample home", style = TextStyle(fontFamily = font, fontSize = TitleSize))
        ExpandablePanel(title = "From the app") {
            BasicText(text = "This panel content comes from the server.", style = TextStyle(fontFamily = font))
        }
        Ticker(count = count.longValue)
        BasicText(text = "Rendered on the server", style = TextStyle(fontFamily = font))
    }
}

@Composable
internal fun TickerEffect(waitForTick: suspend (Duration) -> Unit, period: Duration, onTick: () -> Unit) {
    val wait = rememberUpdatedState(newValue = waitForTick)
    val tick = rememberUpdatedState(newValue = onTick)
    LaunchedEffect(Unit) {
        while (isActive) {
            wait.value(period)
            tick.value()
        }
    }
}
