package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.consumer.PlacedComponentScope
import dev.tonholo.ssrcompose.consumer.internal.read.PlacedProblemReporter
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.message.PlacedComponent

/**
 * Draws the app component [node] with its binding from [bindings], or draws nothing when no binding has its name.
 * A value its binding cannot read goes to [reporter].
 */
@Composable
internal fun BoundComponent(
    node: DocumentNode.Component,
    bindings: ComponentBindings,
    reporter: PlacedProblemReporter,
) {
    val binding = bindings.find(name = node.name) ?: return
    val scope = remember(node, reporter) {
        PlacedComponentScope(placed = node.toPlacedComponent(), problems = reporter)
    }
    binding(scope)
}

private fun DocumentNode.Component.toPlacedComponent() =
    PlacedComponent(name = name, values = values, callbacks = callbacks)
