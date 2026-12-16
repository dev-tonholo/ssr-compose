package dev.tonholo.ssrcompose.samples.server

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.tonholo.ssrcompose.producer.CatalogScope
import dev.tonholo.ssrcompose.producer.LocalConsumer
import dev.tonholo.ssrcompose.samples.server.bridge.v1.Ticker
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay

private const val ROW_COUNT = 1_000
private const val SECTION_COUNT = 99
private const val ROWS_PER_SECTION = 25
private const val NO_TICKS_LABEL = 0L
private const val SECOND_WORD_OFFSET = 3
private val SlowTick = 1.seconds
private val FastTick = 100.milliseconds
private val Words = listOf("alpha", "beta", "gamma", "delta", "omega", "sigma", "kappa", "theta")
private val ScreenPadding = 16.dp
private val RowSpacing = 4.dp
private val CellSpacing = 8.dp
private val SectionSpacing = 2.dp
private val InnerSpacing = 6.dp
private val RowTextSize = 16.sp
private val ItemTextSize = 14.sp

internal enum class ProbeShape(val prefix: String) {
    Home(prefix = "home"),
    Rows(prefix = "rows"),
    Nodes(prefix = "nodes"),
    RowsPanel(prefix = "rows-panel"),
}

/**
 * One measurement screen. [period] is the time between ticks, or null for a screen that never changes.
 * The first ticker is the one that changes.
 */
internal data class ProbeScreen(val shape: ProbeShape, val period: Duration?) {
    val name: String get() = "${shape.prefix}-${period?.inWholeMilliseconds ?: NO_TICKS_LABEL}"

    @Composable
    fun Content(
        waitForTick: suspend (Duration) -> Unit = { delay(it) },
        tickValue: () -> Long = ::serverClockMillis,
    ) {
        when (shape) {
            ProbeShape.Home -> HomeScreenV1(
                waitForTick = waitForTick,
                period = checkNotNull(value = period) { "$name needs a tick period" },
                nextCount = { tickValue() },
            )
            ProbeShape.Rows -> RowsScreen(period = period, waitForTick = waitForTick, tickValue = tickValue)
            ProbeShape.Nodes -> NodesScreen(period = period, waitForTick = waitForTick, tickValue = tickValue)
            ProbeShape.RowsPanel -> RowsPanelScreen()
        }
    }
}

internal val ProbeScreens = listOf(
    ProbeScreen(shape = ProbeShape.Home, period = SlowTick),
    ProbeScreen(shape = ProbeShape.Home, period = FastTick),
    ProbeScreen(shape = ProbeShape.Rows, period = SlowTick),
    ProbeScreen(shape = ProbeShape.Rows, period = FastTick),
    ProbeScreen(shape = ProbeShape.Rows, period = null),
    ProbeScreen(shape = ProbeShape.Nodes, period = SlowTick),
    ProbeScreen(shape = ProbeShape.Nodes, period = FastTick),
    ProbeScreen(shape = ProbeShape.RowsPanel, period = null),
)

internal fun CatalogScope.probeScreens() {
    ProbeScreens.forEach { probe -> screen(name = probe.name) { probe.Content() } }
}

internal fun serverClockMillis(): Long = System.currentTimeMillis()

@Composable
private fun ChangingCount(period: Duration?, waitForTick: suspend (Duration) -> Unit, tickValue: () -> Long): Long {
    val count = remember { mutableLongStateOf(value = 0L) }
    if (period != null) {
        TickerEffect(waitForTick = waitForTick, period = period, onTick = { count.longValue = tickValue() })
    }
    return count.longValue
}

@Composable
private fun RowsScreen(period: Duration?, waitForTick: suspend (Duration) -> Unit, tickValue: () -> Long) {
    val count = ChangingCount(period = period, waitForTick = waitForTick, tickValue = tickValue)
    val font = LocalConsumer.current.fonts.default
    Column(
        modifier = Modifier.verticalScroll(state = rememberScrollState()).padding(all = ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(space = RowSpacing),
    ) {
        Ticker(count = count)
        for (index in 1..ROW_COUNT) {
            Row(horizontalArrangement = Arrangement.spacedBy(space = CellSpacing)) {
                BasicText(
                    text = "Row $index ${Words[index % Words.size]}",
                    style = TextStyle(fontFamily = font, fontSize = RowTextSize),
                )
                Ticker(count = index.toLong())
            }
        }
    }
}

@Composable
private fun NodesScreen(period: Duration?, waitForTick: suspend (Duration) -> Unit, tickValue: () -> Long) {
    val count = ChangingCount(period = period, waitForTick = waitForTick, tickValue = tickValue)
    val font = LocalConsumer.current.fonts.default
    val style = TextStyle(fontFamily = font, fontSize = ItemTextSize)
    Column(
        modifier = Modifier.verticalScroll(state = rememberScrollState()).padding(all = ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(space = RowSpacing),
    ) {
        Ticker(count = count)
        for (section in 1..SECTION_COUNT) {
            NodesSection(section = section, style = style)
        }
    }
}

@Composable
private fun NodesSection(section: Int, style: TextStyle) {
    Column(verticalArrangement = Arrangement.spacedBy(space = SectionSpacing)) {
        Ticker(count = section.toLong())
        for (row in 1..ROWS_PER_SECTION) {
            NodesItem(section = section, row = row, style = style)
        }
    }
}

@Composable
private fun NodesItem(section: Int, row: Int, style: TextStyle) {
    Row(horizontalArrangement = Arrangement.spacedBy(space = InnerSpacing)) {
        BasicText(text = "Item $section.$row ${Words[row % Words.size]}", style = style)
        BasicText(text = "${Words[(row + SECOND_WORD_OFFSET) % Words.size]} value", style = style)
    }
}
