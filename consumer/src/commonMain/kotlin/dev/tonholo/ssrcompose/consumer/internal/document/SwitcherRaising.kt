package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.unit.Constraints
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableSet

private const val RAISED = 1f
private const val NOT_RAISED = 0f

/** What raises the nodes of the drawn document, or null when it has nothing to raise. */
internal val LocalSwitcherRaising = staticCompositionLocalOf<SwitcherRaising?> { null }

/** The raising of [document], or null when no choices are provided or it holds no switcher. */
@Composable
internal fun rememberSwitcherRaising(document: ScreenDocument): SwitcherRaising? {
    val choices = LocalSwitcherChoices.current
    val raising = remember(choices) { choices?.let { SwitcherRaising(choices = it) } }
    val holdsSwitcher = remember(raising, document) {
        raising != null &&
            document.root.depthFirst { node -> node.allChildren }.any { node -> node is DocumentNode.Switcher }
    }
    return raising?.takeIf { holdsSwitcher }?.also { it.root = document.root }
}

/** Raises each switcher whose shown variant passes its box, with its ancestors below the root. */
@Stable
internal class SwitcherRaising(private val choices: SwitcherChoices) {
    var root: DocumentNode? by mutableStateOf(value = null, policy = referentialEqualityPolicy())

    private val raised: ImmutableSet<Int> by derivedStateOf(policy = structuralEqualityPolicy()) {
        root?.let { raisedIds(root = it, variantOf = choices::variantOf) } ?: persistentSetOf()
    }

    fun isRaised(id: Int): Boolean = id in raised
}

/** Places the node [id] above its later siblings while [raising] raises it. */
internal fun Modifier.raisedBy(raising: SwitcherRaising?, id: Int): Modifier =
    if (raising == null) this else this then RaisedElement(raising = raising, id = id)

private class NodePath(val node: DocumentNode, val parent: NodePath?)

private fun raisedIds(root: DocumentNode, variantOf: (DocumentNode.Switcher) -> Int): ImmutableSet<Int> {
    val raised = HashSet<Int>()
    val pending = ArrayDeque(elements = listOf(NodePath(node = root, parent = null)))
    while (pending.isNotEmpty()) {
        val path = pending.removeLast()
        val children = when (val node = path.node) {
            is DocumentNode.Switcher -> node.variants[variantOf(node)].also { shown ->
                if (shown.passesBoxOf(switcher = node)) raised.addWithAncestors(path = path)
            }
            else -> node.allChildren
        }
        children.forEach { child -> pending.addLast(element = NodePath(node = child, parent = path)) }
    }
    return raised.toImmutableSet()
}

private fun List<DocumentNode>.passesBoxOf(switcher: DocumentNode.Switcher): Boolean =
    any { node -> node.x + node.width > switcher.width || node.y + node.height > switcher.height }

private fun MutableSet<Int>.addWithAncestors(path: NodePath) {
    var next: NodePath? = path
    while (next?.parent != null && add(next.node.id)) {
        next = next.parent
    }
}

private data class RaisedElement(val raising: SwitcherRaising, val id: Int) : ModifierNodeElement<RaisedNode>() {
    override fun create() = RaisedNode(raising = raising, id = id)

    override fun update(node: RaisedNode) {
        node.raising = raising
        node.id = id
    }
}

private class RaisedNode(var raising: SwitcherRaising, var id: Int) : Modifier.Node(), LayoutModifierNode {
    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = measurable.measure(constraints = constraints)
        return layout(width = placeable.width, height = placeable.height) {
            placeable.place(x = 0, y = 0, zIndex = if (raising.isRaised(id = id)) RAISED else NOT_RAISED)
        }
    }
}
