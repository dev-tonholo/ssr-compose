package dev.tonholo.ssrcompose.producer.probe

import androidx.compose.ui.Modifier
import androidx.compose.ui.node.ModifierNodeElement

/** Probe only: waits for a delayed callback when its node is detached, in the middle of a removal. */
internal data object GateOnDetach : ModifierNodeElement<GateNode>() {
    override fun create(): GateNode = GateNode()

    override fun update(node: GateNode) = Unit
}

internal class GateNode : Modifier.Node() {
    override fun onDetach() {
        IndexProbe.awaitCallback()
    }
}
