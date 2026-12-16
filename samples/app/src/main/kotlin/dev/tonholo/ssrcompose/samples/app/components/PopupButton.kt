package dev.tonholo.ssrcompose.samples.app.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup

private val ButtonHeight = 48.dp
private val PopupPadding = 12.dp
private val PopupBorderWidth = 1.dp
private val Choices = listOf("First choice", "Second choice", "Third choice")

/** A button that opens a popup of choices below it, for checking a popup that stays open while the screen scrolls. */
@Composable
internal fun PopupButton(label: String, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    val below = with(LocalDensity.current) { IntOffset(x = 0, y = ButtonHeight.roundToPx()) }
    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .heightIn(min = ButtonHeight)
                .clickable(role = Role.Button, onClick = { open = true }),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicText(text = label)
        }
        if (open) {
            Popup(alignment = Alignment.TopStart, offset = below, onDismissRequest = { open = false }) {
                Column(
                    modifier = Modifier
                        .background(color = Color.White)
                        .border(width = PopupBorderWidth, color = Color.DarkGray),
                ) {
                    Choices.forEach { choice ->
                        BasicText(
                            text = choice,
                            modifier = Modifier
                                .clickable(role = Role.Button, onClick = { open = false })
                                .padding(all = PopupPadding),
                        )
                    }
                }
            }
        }
    }
}
