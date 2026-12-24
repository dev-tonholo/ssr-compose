package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import dev.tonholo.ssrcompose.core.document.Click
import dev.tonholo.ssrcompose.core.message.ActionId

/** Hears the action of each remote click the user taps. */
internal val LocalRemoteClick = staticCompositionLocalOf<(ActionId) -> Unit> { {} }

/** Hears each switch the user makes, with the node id of the switcher and the variant it now shows. */
internal val LocalSwitched = staticCompositionLocalOf<(switcher: Int, variant: Int) -> Unit> { { _, _ -> } }

/**
 * Makes the node tappable. [Click.Remote] goes to [LocalRemoteClick]. [Click.Local] goes to [LocalSwitcherChoices]
 * and [LocalSwitched], and is not tappable without choices.
 */
@Composable
internal fun Modifier.nodeClick(click: Click?): Modifier = when (click) {
    null -> this
    is Click.Remote -> remoteClick(click = click)
    is Click.Local -> localClick(click = click)
}

@Composable
private fun Modifier.remoteClick(click: Click.Remote): Modifier {
    val onRemoteClick = LocalRemoteClick.current
    return this then Modifier.clickable(onClickLabel = click.label, role = click.role?.toRole()) {
        onRemoteClick(click.action)
    }
}

@Composable
private fun Modifier.localClick(click: Click.Local): Modifier {
    val choices = LocalSwitcherChoices.current ?: return this
    val onSwitched = LocalSwitched.current
    return this then Modifier.clickable {
        choices.choose(switcher = click.switcher, variant = click.variant)
        onSwitched(click.switcher, click.variant)
    }
}
