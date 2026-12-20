package dev.tonholo.ssrcompose.consumer.internal.screen

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.unit.Constraints
import dev.tonholo.ssrcompose.consumer.internal.document.AppliedDocument

/**
 * Keeps content with a reported problem off the screen in the frame that composed it.
 * A new [applied] places the content again and measures nothing.
 */
internal fun Modifier.placedOnlyWithoutProblems(
    problems: PlacedProblems,
    applied: AppliedDocument,
): Modifier = this then PlacedOnlyWithoutProblemsElement(problems = problems, applied = applied)

private data class PlacedOnlyWithoutProblemsElement(
    val problems: PlacedProblems,
    val applied: AppliedDocument,
) : ModifierNodeElement<PlacedOnlyWithoutProblemsNode>() {
    override fun create() = PlacedOnlyWithoutProblemsNode(gate = PlacementGate(problems = problems, applied = applied))

    override fun update(node: PlacedOnlyWithoutProblemsNode) {
        node.gate = PlacementGate(problems = problems, applied = applied)
    }
}

private data class PlacementGate(val problems: PlacedProblems, val applied: AppliedDocument)

/**
 * The gate is snapshot state read while placing, so a new one places again in the lookahead pass and in the normal
 * pass, and measures nothing.
 */
private class PlacedOnlyWithoutProblemsNode(gate: PlacementGate) : Modifier.Node(), LayoutModifierNode {
    var gate by mutableStateOf(value = gate)

    override val shouldAutoInvalidate: Boolean
        get() = false

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = measurable.measure(constraints = constraints)
        return layout(width = placeable.width, height = placeable.height) {
            val current = gate
            if (current.problems.firstComponent(applied = current.applied) == null) placeable.place(x = 0, y = 0)
        }
    }
}
