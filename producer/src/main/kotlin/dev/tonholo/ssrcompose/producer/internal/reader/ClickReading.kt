package dev.tonholo.ssrcompose.producer.internal.reader

import androidx.compose.ui.semantics.AccessibilityAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import dev.tonholo.ssrcompose.core.document.Click
import dev.tonholo.ssrcompose.core.message.ActionId

private const val CLICK_ACTION_PREFIX = "c"

/** What a tap on the node does, or null when it has no click or is disabled. */
internal fun SemanticsNode.clickAction(): AccessibilityAction<() -> Boolean>? =
    if (SemanticsProperties.Disabled in config) null else config.getOrNull(SemanticsActions.OnClick)

/** The action ID of the click of the node with the semantics id [nodeId]. */
internal fun actionIdOf(nodeId: Int): ActionId = ActionId("$CLICK_ACTION_PREFIX$nodeId")

internal fun SemanticsNode.readClick(): Click.Remote? = clickAction()?.let { click ->
    Click.Remote(
        action = actionIdOf(nodeId = id),
        label = click.label,
        role = config.getOrNull(SemanticsProperties.Role)?.toNodeRole(),
    )
}
