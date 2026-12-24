package dev.tonholo.ssrcompose.producer.internal.reader

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.producer.internal.hole.ComponentHoleKey
import dev.tonholo.ssrcompose.producer.internal.hole.SlotKey
import dev.tonholo.ssrcompose.producer.internal.switcher.SwitcherKey
import dev.tonholo.ssrcompose.producer.internal.switcher.SwitcherSemantics
import dev.tonholo.ssrcompose.producer.internal.switcher.SwitcherToken
import dev.tonholo.ssrcompose.producer.internal.switcher.SwitcherVariantKey

internal fun SemanticsNode.switcherIds(density: Density): Map<SwitcherToken, Int> = buildMap {
    val remaining = ArrayDeque(elements = listOf(this@switcherIds))
    while (remaining.isNotEmpty()) {
        val node = remaining.removeLast()
        if (!node.layoutInfo.isPlaced) continue
        node.config.getOrNull(SwitcherKey)?.let { switcher -> put(key = switcher.token, value = node.id) }
        remaining.addAll(elements = node.sentChildren(density = density))
    }
}

private fun SemanticsNode.sentChildren(density: Density): List<SemanticsNode> {
    val info = config.getOrNull(ComponentHoleKey) ?: return children
    val spaces = info.reportedSlots(density = density)
    return children.filter { child -> child.config.getOrNull(SlotKey) in spaces }
}

internal fun SemanticsNode.refuseSwitcherModifier(isDecorated: Boolean, isScrolled: Boolean) {
    val isRead = config.isClearingSemantics || SemanticsActions.OnClick in config || readSemantics() != null
    if (isDecorated || isScrolled || isRead) refuse(reason = NotSendableReason.SwitcherModifier)
}

internal fun SemanticsNode.readSwitcher(
    switcher: SwitcherSemantics,
    parent: NodeBox,
    density: Float,
    readVariant: (variant: SemanticsNode, box: NodeBox) -> List<DocumentNode>,
): DocumentNode.Switcher {
    val box = layoutInfo.coordinates.toNodeBox()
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
