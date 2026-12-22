package dev.tonholo.ssrcompose.producer.load

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.IntState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.producer.LocalConsumer
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import dev.tonholo.ssrcompose.producer.memory.FiftyRows
import dev.tonholo.ssrcompose.producer.testing.robotoStyle

private const val TEXT_SIZE_SP = 14
private const val GAP_DP = 8

internal const val ROW_TEXT_START = "Row "

internal fun rowText(row: Int, number: Int): String = "$ROW_TEXT_START$row of screen $number"

/**
 * The 50-row screen of the cost runs, with the texts of each session its own. The first row also shows [counter].
 */
@Composable
internal fun RowsScreen(counter: IntState) {
    val number = LocalConsumer.current.app.flavor.toInt()
    val style = robotoStyle(sizeSp = TEXT_SIZE_SP)
    FiftyRows { row ->
        ScaledBasicText(text = rowText(row = row, number = number), style = style)
        Spacer(modifier = Modifier.width(GAP_DP.dp))
        if (row == 0) {
            ScaledBasicText(text = "Count ${counter.intValue}", style = style)
        } else {
            ScaledBasicText(text = "Value ${row * (number + 1)}", style = style)
        }
    }
}
