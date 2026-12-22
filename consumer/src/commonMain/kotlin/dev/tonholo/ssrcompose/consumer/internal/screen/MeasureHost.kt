package dev.tonholo.ssrcompose.consumer.internal.screen

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Remeasurement
import androidx.compose.ui.layout.RemeasurementModifier
import androidx.compose.ui.layout.SubcomposeLayoutState.PrecomposedSlotHandle
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateMeasurementForSubtree
import androidx.compose.ui.unit.Constraints
import dev.tonholo.ssrcompose.consumer.internal.session.PendingDocument

/** Measures the slot of the layout that has [modifier], also while the parent of that layout is not measured. */
internal class MeasureHost {
    private var remeasurement: Remeasurement? = null
    private var node: HostNode? = null

    /** The document the layout held when it was last measured. */
    var measuredByLayout: PendingDocument? = null

    val modifier: Modifier = object : RemeasurementModifier {
        override fun onRemeasurementAvailable(remeasurement: Remeasurement) {
            this@MeasureHost.remeasurement = remeasurement
        }
    }.then(other = HostElement(host = this))

    /** Measures every node again. Call it for a held document that a layout pass did not measure. */
    fun measureAll(slot: PrecomposedSlotHandle) {
        node?.takeIf { it.isAttached }?.invalidateMeasurementForSubtree()
        if (slot.placeablesCount > 0) {
            slot.premeasure(index = 0, constraints = Constraints())
        } else {
            remeasurement?.forceRemeasure()
        }
    }

    private class HostNode(var host: MeasureHost) : Modifier.Node() {
        override fun onAttach() {
            host.node = this
        }
    }

    private data class HostElement(private val host: MeasureHost) : ModifierNodeElement<HostNode>() {
        override fun create() = HostNode(host = host)

        override fun update(node: HostNode) {
            node.host = host
            host.node = node
        }
    }
}
