package dev.tonholo.ssrcompose.samples.app.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private val ToggleHeight = 48.dp
private val PanelPadding = 8.dp

/** Shows a server slot beside the header when collapsed and below it when expanded. */
@Composable
internal fun ExpandablePanel(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val onToggle = { expanded = !expanded }
    if (expanded) {
        Column(modifier = modifier) {
            PanelHeader(title = title, expanded = true, onToggle = onToggle, modifier = Modifier.fillMaxWidth())
            BasicText(
                text = "The app keeps this panel open while the server updates the screen.",
                modifier = Modifier.padding(all = PanelPadding),
            )
            Box(modifier = Modifier.fillMaxWidth()) { content() }
        }
    } else {
        Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
            PanelHeader(title = title, expanded = false, onToggle = onToggle, modifier = Modifier.weight(weight = 1f))
            Box(modifier = Modifier.weight(weight = 1f)) { content() }
        }
    }
}

@Composable
private fun PanelHeader(title: String, expanded: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        BasicText(
            text = title,
            modifier = Modifier.weight(weight = 1f).padding(horizontal = PanelPadding),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Box(
            modifier = Modifier
                .heightIn(min = ToggleHeight)
                .clickable(role = Role.Button, onClick = onToggle)
                .padding(horizontal = PanelPadding),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(text = if (expanded) "Show less" else "Show more")
        }
    }
}
