package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.consumer.PlacedComponentScope
import dev.tonholo.ssrcompose.consumer.internal.read.ComponentCall
import dev.tonholo.ssrcompose.consumer.internal.read.PlacedProblemReporter
import dev.tonholo.ssrcompose.core.document.DocumentNode

/**
 * Draws the app component [node] with its binding from [bindings], or draws nothing when no binding has its name.
 * A missing binding, and a value its binding cannot read, go to [reporter].
 */
@Composable
internal fun BoundComponent(
    node: DocumentNode.Component,
    bindings: ComponentBindings,
    reporter: PlacedProblemReporter,
) {
    val binding = bindings.find(name = node.name)
    if (binding == null) {
        reporter.report(call = node.toComponentCall())
        return
    }
    val scope = remember(node, reporter) {
        PlacedComponentScope(call = node.toComponentCall(), problems = reporter)
    }
    binding(scope)
}

internal fun DocumentNode.Component.toComponentCall(): ComponentCall =
    ComponentCall(name = name, values = values, callbacks = callbacks, slotNames = slots.keys)
