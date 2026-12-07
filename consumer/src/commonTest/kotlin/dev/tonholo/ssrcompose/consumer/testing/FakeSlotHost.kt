package dev.tonholo.ssrcompose.consumer.testing

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalContext
import androidx.compose.ui.unit.Constraints
import dev.tonholo.ssrcompose.consumer.internal.document.SlotCopy
import dev.tonholo.ssrcompose.consumer.internal.document.SlotHost
import dev.tonholo.ssrcompose.core.document.DocumentNode

/** A [SlotHost] that hands each node a slot draws to [onDraw] and each copy that leaves to [onGone]. */
internal class FakeSlotHost(
    private val onGone: (SlotCopy) -> Unit = {},
    private val onDraw: (DocumentNode) -> Unit = {},
) : SlotHost {
    @Composable
    override fun SlotNode(node: DocumentNode) {
        onDraw(node)
    }

    override fun slotMeasured(copy: SlotCopy, constraints: Constraints) = Unit

    override fun slotLocalsChanged(copy: SlotCopy, context: CompositionLocalContext) = Unit

    override fun slotGone(copy: SlotCopy) = onGone(copy)
}
