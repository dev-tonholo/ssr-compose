package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import dev.tonholo.ssrcompose.core.document.DocumentNode

/** Draws the nodes a [PlacedNodes] places, each as exactly one layout. */
@Stable
internal interface NodeDrawing {
    @Composable
    fun Draw(node: DocumentNode)
}
