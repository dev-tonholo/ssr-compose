package dev.tonholo.ssrcompose.producer.testing

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.core.document.Click
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.message.ActionId

private const val TAPPABLE_SIZE_DP = 100

@Composable
internal fun Tappable(enabled: Boolean = true, onClick: () -> Unit) {
    Box(modifier = Modifier.size(TAPPABLE_SIZE_DP.dp).clickable(enabled = enabled, onClick = onClick))
}

/** A click whose lambda holds the count of the composition that made it. */
@Composable
internal fun TapCounter() {
    var count by remember { mutableIntStateOf(value = 0) }
    val next = count + 1
    Box(modifier = Modifier.size(TAPPABLE_SIZE_DP.dp).clickable { count = next }) {
        ShownText(text = "Tapped $count times")
    }
}

/** The actions of the remote clicks of the screen's top boxes, in the order the screen placed them. */
internal fun DocumentNode.Box.tapActions(): List<ActionId> =
    children.mapNotNull { node -> ((node as? DocumentNode.Box)?.click as? Click.Remote)?.action }
