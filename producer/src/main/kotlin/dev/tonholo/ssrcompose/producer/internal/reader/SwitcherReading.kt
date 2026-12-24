package dev.tonholo.ssrcompose.producer.internal.reader

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.producer.internal.hole.ComponentHoleKey
import dev.tonholo.ssrcompose.producer.internal.switcher.SwitcherSemantics
import dev.tonholo.ssrcompose.producer.internal.switcher.SwitcherVariantKey

internal fun SemanticsNode.refuseSwitcherModifier(isDecorated: Boolean, isScrolled: Boolean) {
    val isRead = SemanticsActions.OnClick in config || readSemantics() != null
    if (isDecorated || isScrolled || isRead) refuse(reason = NotSendableReason.SwitcherModifier)
}

internal fun SemanticsNode.readSwitcher(
    switcher: SwitcherSemantics,
    parent: NodeBox,
    density: Float,
    readVariant: (variant: SemanticsNode, box: NodeBox) -> List<DocumentNode>,
): DocumentNode.Switcher {
    val box = ownBox()
    val placement = box.placedIn(parent = parent, density = density)
    val wrappers = children.filter { child -> SwitcherVariantKey in child.config }
        .sortedBy { child -> child.config[SwitcherVariantKey] }
    if (wrappers.any { wrapper -> wrapper.holdsComponent() }) refuse(reason = NotSendableReason.ComponentInSwitcher)
    val variants = wrappers.map { wrapper -> readVariant(wrapper, box) }
    val nodes = variants.flatten()
    val widest = maxOf(
        placement.width,
        wrappers.maxOf { wrapper -> wrapper.size.width / density },
        nodes.maxOfOrNull { node -> node.x + node.width } ?: 0f,
    )
    val tallest = maxOf(
        placement.height,
        wrappers.maxOf { wrapper -> wrapper.size.height / density },
        nodes.maxOfOrNull { node -> node.y + node.height } ?: 0f,
    )
    return documentValue {
        DocumentNode.Switcher(
            id = id,
            x = placement.x,
            y = placement.y,
            width = placement.width,
            height = placement.height,
            selected = switcher.selected(),
            largestWidth = widest,
            largestHeight = tallest,
            variants = variants,
        )
    }
}

private fun SemanticsNode.holdsComponent(): Boolean =
    layoutInfo.isPlaced && (ComponentHoleKey in config || children.any { child -> child.holdsComponent() })
