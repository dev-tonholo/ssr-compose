package dev.tonholo.ssrcompose.samples.server.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.tonholo.ssrcompose.producer.LocalConsumer
import dev.tonholo.ssrcompose.producer.ProducerBuilder
import dev.tonholo.ssrcompose.samples.server.TickerEffect
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private const val CATALOG_VERSION = "empty"
private const val SCREEN_NAME = "server-only"
private const val SECTION_COUNT = 20
private const val INITIAL_UPDATE = 0
private val UpdatePeriod = 3.seconds
private val ScreenPadding = 16.dp
private val SectionSpacing = 8.dp
private val SectionHeight = 64.dp
private val BorderWidth = 1.dp
private val SectionBackground = Color(0xFFE8EFF7)
private val SectionBorder = Color(0xFF52647A)
private val TextSize = 18.sp

internal fun ProducerBuilder.emptyCatalog(waitForTick: suspend (Duration) -> Unit) {
    catalog(version = CATALOG_VERSION) {
        screen(name = SCREEN_NAME) { EmptyCatalogScreen(waitForTick = waitForTick) }
    }
}

@Composable
private fun EmptyCatalogScreen(waitForTick: suspend (Duration) -> Unit, modifier: Modifier = Modifier) {
    val update = remember { mutableIntStateOf(value = INITIAL_UPDATE) }
    TickerEffect(waitForTick = waitForTick, period = UpdatePeriod, onTick = { update.intValue++ })
    val style = TextStyle(color = Color.Black, fontFamily = LocalConsumer.current.fonts.default, fontSize = TextSize)
    Column(
        modifier = modifier.verticalScroll(state = rememberScrollState()).padding(all = ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(space = SectionSpacing),
    ) {
        BasicText(text = "Server update ${update.intValue}", style = style)
        for (section in 1..SECTION_COUNT) {
            ServerSection(number = section, style = style, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun ServerSection(number: Int, style: TextStyle, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .heightIn(min = SectionHeight)
            .background(color = SectionBackground)
            .border(width = BorderWidth, color = SectionBorder)
            .padding(all = ScreenPadding),
    ) {
        BasicText(text = "Section $number", style = style)
    }
}
