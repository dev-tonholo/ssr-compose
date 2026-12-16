package dev.tonholo.ssrcompose.samples.server

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.tonholo.ssrcompose.producer.LocalConsumer
import dev.tonholo.ssrcompose.samples.server.bridge.v1.FocusField
import dev.tonholo.ssrcompose.samples.server.bridge.v1.PlacementProbe
import dev.tonholo.ssrcompose.samples.server.bridge.v1.PopupButton

private const val PANEL_ROW_COUNT = 150
private const val NEAR_FIELD_ROW = 3
private const val POPUP_ROW = 8
private const val FAR_FIELD_ROW = 60
private const val PLACEMENT_ROW = 90
private val PanelPadding = 16.dp
private val PanelRowSpacing = 4.dp
private val PanelRowPadding = 8.dp
private val PanelTextSize = 16.sp
private val PanelWords = listOf("alpha", "beta", "gamma", "delta", "omega", "sigma", "kappa", "theta")

/**
 * A probe screen for the hand checks of a scroll that places only the rows near its viewport. Its root is one
 * vertical scroll of plain rows. A field is at row 3 and another at row 60, about three viewports down on a phone, a
 * button that opens a popup is at row 8, and a probe that logs its placement is at row 90.
 */
@Composable
internal fun RowsPanelScreen(modifier: Modifier = Modifier) {
    val style = TextStyle(fontFamily = LocalConsumer.current.fonts.default, fontSize = PanelTextSize)
    Column(
        modifier = modifier.verticalScroll(state = rememberScrollState()).padding(all = PanelPadding),
        verticalArrangement = Arrangement.spacedBy(space = PanelRowSpacing),
    ) {
        for (index in 1..PANEL_ROW_COUNT) {
            when (index) {
                NEAR_FIELD_ROW -> FocusField(label = "Field at row $index")
                POPUP_ROW -> PopupButton(label = "Open the popup at row $index")
                FAR_FIELD_ROW -> FocusField(label = "Field at row $index")
                PLACEMENT_ROW -> PlacementProbe(label = "Placement probe at row $index")
                else -> BasicText(
                    text = "Row $index ${PanelWords[index % PanelWords.size]}",
                    modifier = Modifier.padding(vertical = PanelRowPadding),
                    style = style,
                )
            }
        }
    }
}
