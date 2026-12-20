package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout

/** How often Compose measured and placed the node that carries [counted]. */
internal class LayoutCounts {
    var measured = 0
        private set
    var placed = 0
        private set

    fun measure() {
        measured += 1
    }

    fun place() {
        placed += 1
    }

    fun reset() {
        measured = 0
        placed = 0
    }
}

/** Counts each time Compose measures and each time it places the node, whatever the reason. */
internal fun Modifier.counted(counts: LayoutCounts): Modifier = this then Modifier.layout { measurable, constraints ->
    counts.measure()
    val placeable = measurable.measure(constraints = constraints)
    layout(width = placeable.width, height = placeable.height) {
        counts.place()
        placeable.place(x = 0, y = 0)
    }
}
