package dev.tonholo.ssrcompose.producer.testing

import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.producer.internal.ScreenFrame
import kotlin.test.assertIs

internal fun ScreenFrame.sent(): ScreenFrame.Sent = assertIs<ScreenFrame.Sent>(value = this)

/** The one component called [name] that the frame's document holds, in any slot. */
internal fun ScreenFrame.component(name: String): DocumentNode.Component =
    sent().document.root.components().single { component -> component.name == name }

internal fun DocumentNode.components(): List<DocumentNode.Component> = when (this) {
    is DocumentNode.Text -> emptyList()
    is DocumentNode.Box -> children.flatMap { it.components() }
    is DocumentNode.Scroll -> children.flatMap { it.components() }
    is DocumentNode.Switcher -> variants.flatten().flatMap { it.components() }
    is DocumentNode.Component -> listOf(this) + slots.values.flatMap { slot ->
        slot.nodes.flatMap { it.components() }
    }
}
