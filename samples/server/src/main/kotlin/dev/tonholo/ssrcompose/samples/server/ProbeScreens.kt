package dev.tonholo.ssrcompose.samples.server

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LongState
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.tonholo.ssrcompose.producer.CatalogScope
import dev.tonholo.ssrcompose.producer.LocalConsumer
import dev.tonholo.ssrcompose.samples.server.bridge.v1.Ticker
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.delay

private const val ROW_COUNT = 1_000
private const val SMALL_ROW_COUNT = 100
private const val SECTION_COUNT = 99
private const val ROWS_PER_SECTION = 25
private const val NO_TICKS_LABEL = 0L
private const val SECOND_WORD_OFFSET = 3
private const val CHANGING_ROW = 1
private const val CHANGING_VALUE_DIGITS = 4
private const val CHANGING_VALUE_MODULO = 10_000L
private const val CHANGING_VALUE_PAD = '0'
private val SlowTick = 1.seconds
private val FastTick = 100.milliseconds
private val FrameTick = 16.milliseconds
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
    SingleRow(prefix = "single-row"),
    SingleRowSmall(prefix = "single-row-of-100rows"),
    RowOnTop(prefix = "row-on-top"),
}

/**
 * One measurement screen. [period] is the time between ticks, or null for a screen that never changes.
 * The first ticker is the one that changes, except on [ProbeShape.SingleRow], [ProbeShape.SingleRowSmall]
 * and [ProbeShape.RowOnTop], which have no ticker above their rows.
 */
internal data class ProbeScreen(val shape: ProbeShape, val period: Duration?) {
    val name: String get() = "${shape.prefix}-${period?.inWholeMilliseconds ?: NO_TICKS_LABEL}"

    @Composable
    fun Content(
        clock: TimeSource.WithComparableMarks = TimeSource.Monotonic,
        waitForTick: suspend (Duration) -> Unit = remember(clock) { waitForTick(clock = clock) },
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
            ProbeShape.SingleRow -> SingleRowScreen(
                rowCount = ROW_COUNT,
                period = period,
                waitForTick = waitForTick,
                tickValue = tickValue,
            )
            ProbeShape.SingleRowSmall -> SingleRowScreen(
                rowCount = SMALL_ROW_COUNT,
                period = period,
                waitForTick = waitForTick,
                tickValue = tickValue,
            )
            ProbeShape.RowOnTop -> RowOnTopScreen(rowCount = ROW_COUNT, period = period, waitForTick = waitForTick)
        }
    }

    /** The wait between two ticks of this screen. A 16 ms screen keeps a fixed rate on [clock]. */
    fun waitForTick(clock: TimeSource.WithComparableMarks): suspend (Duration) -> Unit =
        if (period == FrameTick) FixedRateWaiter(clock = clock)::await else { duration -> delay(duration) }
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
    ProbeScreen(shape = ProbeShape.SingleRow, period = SlowTick),
    ProbeScreen(shape = ProbeShape.SingleRow, period = FastTick),
    ProbeScreen(shape = ProbeShape.Home, period = FrameTick),
    ProbeScreen(shape = ProbeShape.Rows, period = FrameTick),
    ProbeScreen(shape = ProbeShape.SingleRow, period = FrameTick),
    ProbeScreen(shape = ProbeShape.SingleRowSmall, period = SlowTick),
    ProbeScreen(shape = ProbeShape.SingleRowSmall, period = FastTick),
    ProbeScreen(shape = ProbeShape.SingleRowSmall, period = FrameTick),
    ProbeScreen(shape = ProbeShape.RowOnTop, period = SlowTick),
    ProbeScreen(shape = ProbeShape.RowOnTop, period = FrameTick),
)

internal fun CatalogScope.probeScreens() {
    ProbeScreens.forEach { probe -> screen(name = probe.name) { probe.Content() } }
}

internal fun serverClockMillis(): Long = System.currentTimeMillis()

@Composable
private fun rememberChangingCount(
    period: Duration?,
    waitForTick: suspend (Duration) -> Unit,
    tickValue: () -> Long,
): LongState {
    val count = remember { mutableLongStateOf(value = 0L) }
    if (period != null) {
        TickerEffect(waitForTick = waitForTick, period = period, onTick = { count.longValue = tickValue() })
    }
    return count
}

@Composable
private fun ChangingCount(period: Duration?, waitForTick: suspend (Duration) -> Unit, tickValue: () -> Long): Long =
    rememberChangingCount(period = period, waitForTick = waitForTick, tickValue = tickValue).longValue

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
            CounterRow(index = index, font = font)
        }
    }
}

/**
 * The first [rowCount] rows of [RowsScreen], with no ticker above them. Only the text of row [CHANGING_ROW] changes:
 * it ends in a value with a fixed number of digits, so its size stays the same.
 */
@Composable
private fun SingleRowScreen(
    rowCount: Int,
    period: Duration?,
    waitForTick: suspend (Duration) -> Unit,
    tickValue: () -> Long,
    modifier: Modifier = Modifier,
) {
    val count = rememberChangingCount(period = period, waitForTick = waitForTick, tickValue = tickValue)
    val font = LocalConsumer.current.fonts.default
    Column(
        modifier = modifier.verticalScroll(state = rememberScrollState()).padding(all = ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(space = RowSpacing),
    ) {
        ChangingRow(readCount = { count.longValue }, font = font)
        for (index in CHANGING_ROW + 1..rowCount) {
            CounterRow(index = index, font = font)
        }
    }
}

@Composable
private fun ChangingRow(readCount: () -> Long, font: FontFamily, modifier: Modifier = Modifier) {
    val changingValue = (readCount() % CHANGING_VALUE_MODULO).toString()
        .padStart(length = CHANGING_VALUE_DIGITS, padChar = CHANGING_VALUE_PAD)
    CounterRow(index = CHANGING_ROW, font = font, modifier = modifier, suffix = " $changingValue")
}

@Composable
internal fun CounterRow(index: Int, font: FontFamily, modifier: Modifier = Modifier, suffix: String = "") {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(space = CellSpacing)) {
        BasicText(
            text = "Row $index ${Words[index % Words.size]}$suffix",
            style = TextStyle(fontFamily = font, fontSize = RowTextSize),
        )
        Ticker(count = index.toLong())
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
