package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.core.document.DocumentNode

/** The texts of this node and of everything under it, in document order. */
internal fun DocumentNode.texts(): List<String> = when (this) {
    is DocumentNode.Text -> listOf(text)
    is DocumentNode.Box -> children.flatMap { it.texts() }
    is DocumentNode.Scroll -> children.flatMap { it.texts() }
    is DocumentNode.Switcher -> variants.flatten().flatMap { it.texts() }
    is DocumentNode.Component -> emptyList()
}
