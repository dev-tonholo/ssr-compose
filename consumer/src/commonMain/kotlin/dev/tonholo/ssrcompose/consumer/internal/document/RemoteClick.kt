package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import dev.tonholo.ssrcompose.core.document.Click
import dev.tonholo.ssrcompose.core.message.ActionId

/** Hears the action of each remote click the user taps. */
internal val LocalRemoteClick = staticCompositionLocalOf<(ActionId) -> Unit> { {} }

/** Makes the node tappable when [click] is a [Click.Remote], and reports its action to [LocalRemoteClick]. */
@Composable
internal fun Modifier.remoteClick(click: Click?): Modifier {
    if (click !is Click.Remote) return this
    val onRemoteClick = LocalRemoteClick.current
    return this then Modifier.clickable(onClickLabel = click.label, role = click.role?.toRole()) {
        onRemoteClick(click.action)
    }
}
