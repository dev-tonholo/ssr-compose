package dev.tonholo.ssrcompose.producer.load

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.producer.LocalConsumer
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import dev.tonholo.ssrcompose.producer.memory.FiftyRows
import dev.tonholo.ssrcompose.producer.memory.SCREEN_ROWS
import dev.tonholo.ssrcompose.producer.testing.robotoStyle

private const val TEXT_SIZE_SP = 14
private const val GAP_DP = 8

private const val COUNT_TEXT_START = "Count "

private fun rowText(row: Int, number: Int): String = "Row $row of screen $number"

private fun valueText(row: Int, number: Int): String = "Value ${row * (number + 1)}"

private fun countText(count: Int): String = "$COUNT_TEXT_START$count"

/** The count that this text shows, or null when it is not the counter. */
internal fun String.shownCount(): Int? =
    takeIf { it.startsWith(COUNT_TEXT_START) }?.removePrefix(COUNT_TEXT_START)?.toIntOrNull()

/** Every text of the rows screen of session [number] while its counter shows [count], in document order. */
internal fun rowsScreenTexts(number: Int, count: Int, rows: Int = SCREEN_ROWS): List<String> =
    List(size = rows) { row ->
        val second = if (row == 0) countText(count = count) else valueText(row = row, number = number)
        listOf(rowText(row = row, number = number), second)
    }.flatten()

/**
 * The rows screen of the cost runs, with the texts of each session its own. The first row also shows [counter].
 */
@Composable
internal fun RowsScreen(counter: @Composable () -> Unit, rows: Int = SCREEN_ROWS) {
    val number = LocalConsumer.current.app.flavor.toInt()
    val style = robotoStyle(sizeSp = TEXT_SIZE_SP)
    FiftyRows(rows = rows) { row ->
        ScaledBasicText(text = rowText(row = row, number = number), style = style)
        Spacer(modifier = Modifier.width(GAP_DP.dp))
        if (row == 0) {
            counter()
        } else {
            ScaledBasicText(text = valueText(row = row, number = number), style = style)
        }
    }
}

/** The text of the counter of the rows screen. */
@Composable
internal fun CounterText(count: Int) {
    ScaledBasicText(text = countText(count = count), style = robotoStyle(sizeSp = TEXT_SIZE_SP))
}
