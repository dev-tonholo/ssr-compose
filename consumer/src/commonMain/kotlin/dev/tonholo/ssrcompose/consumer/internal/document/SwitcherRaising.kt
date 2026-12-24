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

private const val RAISED = 1f
private const val NOT_RAISED = 0f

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
    private val byId = HashMap<Int, MutableState<State<Boolean>?>>()
    private var updatedTo: SwitcherDescription? = null

    /** Whether the node [id] is raised, or null when no choice of variants can raise it. Read it in composition. */
    fun raisedStateOf(id: Int): State<Boolean>? = stateOf(id = id).value

    fun update(document: AppliedDocument) {
        val next = document.switchers
        if (next !== updatedTo) {
            replace(previous = updatedTo?.raisableIds.orEmpty(), next = next?.raisableIds.orEmpty())
            updatedTo = next
            description = next
        }
        if (byId.size > document.nodesById.size * 2) byId.keys.retainAll { it in document.nodesById }
    }

    private fun replace(previous: Set<Int>, next: Set<Int>) {
        previous.forEach { id -> if (id !in next) stateOf(id = id).value = null }
        next.forEach { id -> if (id !in previous) stateOf(id = id).value = raisedState(id = id) }
    }

    private fun raisedState(id: Int): State<Boolean> = derivedStateOf {
        description?.raises(id = id) { key -> choices.variantOf(switcher = key) } == true
    }

    private fun stateOf(id: Int): MutableState<State<Boolean>?> = byId.getOrPut(id) { mutableStateOf(null) }
}

/** Places the node above its later siblings while [raised] is true. A null [raised] changes nothing. */
internal fun Modifier.raisedBy(raised: State<Boolean>?): Modifier =
    if (raised == null) this else this then RaisedElement(raised = raised)

private data class RaisedElement(val raised: State<Boolean>) : ModifierNodeElement<RaisedNode>() {
    override fun create() = RaisedNode(raised = raised)

    override fun update(node: RaisedNode) {
        node.raised = raised
    }
}

private class RaisedNode(var raised: State<Boolean>) : Modifier.Node(), LayoutModifierNode {
    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = measurable.measure(constraints = constraints)
        return layout(width = placeable.width, height = placeable.height) {
            placeable.place(x = 0, y = 0, zIndex = if (raised.value) RAISED else NOT_RAISED)
        }
    }
}
