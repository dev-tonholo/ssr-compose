package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.runtime.Composable
import dev.tonholo.ssrcompose.core.document.DocumentNode

/** What the slots of one document tree report their spaces to and draw their nodes with. */
internal interface SlotHost : SlotSpaceReporter {
    @Composable
    fun SlotNode(node: DocumentNode)
}
