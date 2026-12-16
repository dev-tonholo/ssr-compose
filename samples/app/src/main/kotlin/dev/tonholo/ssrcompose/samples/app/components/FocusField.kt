package dev.tonholo.ssrcompose.samples.app.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val FieldMinHeight = 48.dp
private val FieldPadding = 8.dp
private val FieldBorderWidth = 1.dp

/** A labelled text field that takes focus, for checking focus and the Tab key across a scroll. */
@Composable
internal fun FocusField(label: String, modifier: Modifier = Modifier) {
    val state = rememberTextFieldState()
    Column(modifier = modifier) {
        BasicText(text = label)
        BasicTextField(
            state = state,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = FieldMinHeight)
                .border(width = FieldBorderWidth, color = Color.DarkGray)
                .padding(all = FieldPadding),
        )
    }
}
