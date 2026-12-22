package dev.tonholo.ssrcompose.consumer.internal.screen

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.SubcomposeLayoutState
import dev.tonholo.ssrcompose.consumer.internal.session.PendingDocument

/** Holds the pending document for the off-screen tree. */
@Stable
internal class PendingMeasure {
    val slots = SubcomposeLayoutState()

    /** The document the off-screen tree measures in frames, or null. */
    var held: PendingDocument? by mutableStateOf(value = null)
        private set

    /** Takes the latest pending document. */
    fun follow(next: PendingDocument?) {
        held = next
    }
}
