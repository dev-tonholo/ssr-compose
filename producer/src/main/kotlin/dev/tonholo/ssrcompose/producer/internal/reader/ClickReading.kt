package dev.tonholo.ssrcompose.producer.internal.reader

import androidx.compose.ui.semantics.AccessibilityAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import dev.tonholo.ssrcompose.core.document.Click
import dev.tonholo.ssrcompose.core.message.ActionId
import dev.tonholo.ssrcompose.producer.internal.switcher.SwitchTarget
import dev.tonholo.ssrcompose.producer.internal.switcher.SwitchTargetKey
import dev.tonholo.ssrcompose.producer.internal.switcher.SwitcherToken

private const val CLICK_ACTION_PREFIX = "c"
private val CLICK_MODIFIERS =
    setOf("clickable", "combinedClickable", "selectable", "toggleable", "triStateToggleable")

/** A node's semantics keep one click only, so with two of them a tap could run the wrong one. */
internal fun List<InspectedModifier>.refuseSeveralClicks() {
    if (count { it.name in CLICK_MODIFIERS } > 1) refuse(reason = NotSendableReason.SeveralClicks)
}

/** What a tap on the node does, or null when it has no click or is disabled. */
internal fun SemanticsNode.clickAction(): AccessibilityAction<() -> Boolean>? =
    if (SemanticsProperties.Disabled in config) null else config.getOrNull(SemanticsActions.OnClick)

/** The action ID of the click of the node with the semantics id [nodeId]. */
internal fun actionIdOf(nodeId: Int): ActionId = ActionId(value = "$CLICK_ACTION_PREFIX$nodeId")

internal fun SemanticsNode.readClick(switchers: Lazy<Map<SwitcherToken, SentSwitcher>>): Click? =
    clickAction()?.let { click ->
        when (val target = config.getOrNull(SwitchTargetKey)) {
            null -> Click.Remote(
                action = actionIdOf(nodeId = id),
                label = click.label,
                role = config.getOrNull(SemanticsProperties.Role)?.toNodeRole(),
            )

            else -> target.localClickIn(switchers = switchers.value)
        }
    }

private fun SwitchTarget.localClickIn(switchers: Map<SwitcherToken, SentSwitcher>): Click.Local? =
    switchers[switcher]
        ?.takeIf { sent -> variant < sent.variants }
        ?.let { sent -> Click.Local(switcher = sent.id, variant = variant) }
