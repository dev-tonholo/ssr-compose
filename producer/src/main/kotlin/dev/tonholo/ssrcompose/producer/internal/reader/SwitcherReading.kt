package dev.tonholo.ssrcompose.producer.internal.reader

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsPropertyKey
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.producer.internal.hole.ComponentHoleKey
import dev.tonholo.ssrcompose.producer.internal.switcher.SwitcherKey
import dev.tonholo.ssrcompose.producer.internal.switcher.SwitcherSemantics
import dev.tonholo.ssrcompose.producer.internal.switcher.SwitcherVariantKey

private val ALLOWED_SEMANTICS = setOf<SemanticsPropertyKey<*>>(SwitcherKey, SemanticsProperties.TestTag)

internal fun SemanticsNode.refuseSwitcherModifier(isDecorated: Boolean, isScrolled: Boolean) {
    val hasSemantics = config.isClearingSemantics ||
        config.isMergingSemanticsOfDescendants ||
        config.any { (key, _) -> key !in ALLOWED_SEMANTICS }
    if (isDecorated || isScrolled || hasSemantics) refuse(reason = NotSendableReason.SwitcherModifier)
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
    val largest = largestSizeOf(shown = placement, wrappers = wrappers, nodes = variants.flatten(), density = density)
    return documentValue {
        DocumentNode.Switcher(
            id = id,
            x = placement.x,
            y = placement.y,
            width = placement.width,
            height = placement.height,
            selected = switcher.selected(),
            largestWidth = largest.width,
            largestHeight = largest.height,
            variants = variants,
        )
    }
}

private fun largestSizeOf(
    shown: Placement,
    wrappers: List<SemanticsNode>,
    nodes: List<DocumentNode>,
    density: Float,
): Size = Size(
    width = maxOf(
        shown.width,
        wrappers.maxOf { wrapper -> wrapper.size.width / density },
        nodes.maxOfOrNull { node -> node.x + node.width } ?: 0f,
    ),
    height = maxOf(
        shown.height,
        wrappers.maxOf { wrapper -> wrapper.size.height / density },
        nodes.maxOfOrNull { node -> node.y + node.height } ?: 0f,
    ),
)

private fun SemanticsNode.holdsComponent(): Boolean =
    layoutInfo.isPlaced && (ComponentHoleKey in config || children.any { child -> child.holdsComponent() })
