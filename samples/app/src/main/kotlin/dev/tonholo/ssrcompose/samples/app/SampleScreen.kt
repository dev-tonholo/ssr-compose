package dev.tonholo.ssrcompose.samples.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.LocalStateLedMeasurements
import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi

private val SwitchRowHeight = 48.dp
private val SwitchSpacing = 12.dp
private val TrackWidth = 36.dp
private val TrackHeight = 20.dp
private val ThumbSize = 16.dp
private val ThumbInset = (TrackHeight - ThumbSize) / 2

@OptIn(InternalSsrComposeApi::class)
@Composable
internal fun SampleScreen(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    var stateLed by rememberSaveable { mutableStateOf(false) }
    Column(modifier = modifier.safeDrawingPadding()) {
        MeasurementSwitch(
            checked = stateLed,
            onCheckedChange = { stateLed = it },
            modifier = Modifier.fillMaxWidth(),
        )
        Box(modifier = Modifier.weight(weight = 1f)) {
            CompositionLocalProvider(LocalStateLedMeasurements provides stateLed, content = content)
        }
    }
}

@Composable
private fun MeasurementSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .heightIn(min = SwitchRowHeight)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = SwitchSpacing),
        horizontalArrangement = Arrangement.spacedBy(space = SwitchSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SwitchIndicator(checked = checked)
        BasicText(text = "State-led measurements")
    }
}

@Composable
private fun SwitchIndicator(checked: Boolean, modifier: Modifier = Modifier) {
    val trackColor = if (checked) Color.Blue else Color.DarkGray
    Box(
        modifier = modifier
            .size(width = TrackWidth, height = TrackHeight)
            .background(color = trackColor, shape = CircleShape)
            .padding(all = ThumbInset),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(modifier = Modifier.size(size = ThumbSize).background(color = Color.White, shape = CircleShape))
    }
}
