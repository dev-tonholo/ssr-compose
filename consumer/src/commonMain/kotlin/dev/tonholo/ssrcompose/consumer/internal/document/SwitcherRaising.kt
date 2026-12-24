package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.unit.Constraints

private const val NOT_RAISED = 0f

private const val MAX_STATES_PER_NODE = 2

/** What raises the nodes of the drawn document, or null when nothing raises them. */
internal val LocalSwitcherRaising = staticCompositionLocalOf<SwitcherRaising?> { null }

/** The raising of the shown [document], one instance for the life of the screen, or null when no choices are given. */
@Composable
internal fun rememberSwitcherRaising(document: AppliedDocument): SwitcherRaising? {
    val choices = LocalSwitcherChoices.current
    val raising = remember(choices) { choices?.let { SwitcherRaising(choices = it) } }
    raising?.update(document = document)
    return raising
}

/**
 * Which nodes of a shown screen can be raised above their later siblings, one state for each node id, so a node
 * composes again only when it starts or stops being one of them.
 */
@Stable
internal class SwitcherRaising(private val choices: SwitcherChoices) {
    private var description: SwitcherDescription? by mutableStateOf(value = null, policy = referentialEqualityPolicy())
    private val byId = HashMap<Int, MutableState<State<Float>?>>()
    private var updatedTo: SwitcherDescription? = null

    /**
     * The z-index of the node [id], or null when no choice of variants can raise it. Of two raised siblings the earlier
     * one is on top. Read it in composition.
     */
    fun zIndexStateOf(id: Int): State<Float>? = stateOf(id = id).value

    fun update(document: AppliedDocument) {
        val next = document.switchers
        if (next !== updatedTo) {
            replace(previous = updatedTo?.raisableIds.orEmpty(), next = next?.raisableIds.orEmpty())
            updatedTo = next
            description = next
        }
        if (byId.size > document.nodesById.size * MAX_STATES_PER_NODE) byId.keys.retainAll { it in document.nodesById }
    }

    private fun replace(previous: Set<Int>, next: Set<Int>) {
        previous.forEach { id -> if (id !in next) stateOf(id = id).value = null }
        next.forEach { id -> if (id !in previous) stateOf(id = id).value = zIndexState(id = id) }
    }

    private fun zIndexState(id: Int): State<Float> = derivedStateOf {
        val current = description
        val raised = current?.raises(id = id) { key -> choices.variantOf(switcher = key) } == true
        if (raised) current.laterSiblingsOf(id = id).toFloat() else NOT_RAISED
    }

    private fun stateOf(id: Int): MutableState<State<Float>?> =
        byId.getOrPut(key = id) { mutableStateOf(value = null) }
}

/** Places the node at [zIndex]. A null [zIndex] changes nothing. */
internal fun Modifier.raisedTo(zIndex: State<Float>?): Modifier =
    if (zIndex == null) this else this then RaisedElement(zIndex = zIndex)

private data class RaisedElement(val zIndex: State<Float>) : ModifierNodeElement<RaisedNode>() {
    override fun create() = RaisedNode(zIndex = zIndex)

    override fun update(node: RaisedNode) {
        node.zIndex = zIndex
    }
}

private class RaisedNode(var zIndex: State<Float>) : Modifier.Node(), LayoutModifierNode {
    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = measurable.measure(constraints = constraints)
        return layout(width = placeable.width, height = placeable.height) {
            placeable.place(x = 0, y = 0, zIndex = zIndex.value)
        }
    }
}
