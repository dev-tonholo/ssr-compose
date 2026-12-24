package dev.tonholo.ssrcompose.core.testing

import dev.tonholo.ssrcompose.core.document.Click
import dev.tonholo.ssrcompose.core.document.DocumentNode

/** Makes each local click that lost its switcher or variant to an edit a click the producer answers. */
internal fun repairClicks(root: EditableNode) {
    val nodes = root.subtree()
    val variants = nodes.mapNotNull { it.own as? DocumentNode.Switcher }.associate { it.id to it.variants.size }
    nodes.forEach { node ->
        val click = node.own.click as? Click.Local ?: return@forEach
        if (click.variant >= (variants[click.switcher] ?: 0)) node.change(fields = node.own.clickingRemotely())
    }
}

private val DocumentNode.click: Click?
    get() = when (this) {
        is DocumentNode.Box -> click
        is DocumentNode.Text -> click
        is DocumentNode.Scroll, is DocumentNode.Switcher, is DocumentNode.Component -> null
    }

private fun DocumentNode.clickingRemotely(): DocumentNode = when (this) {
    is DocumentNode.Box -> copy(click = remoteClick(id = id))
    is DocumentNode.Text -> copy(click = remoteClick(id = id))
    is DocumentNode.Scroll, is DocumentNode.Switcher, is DocumentNode.Component -> this
}
