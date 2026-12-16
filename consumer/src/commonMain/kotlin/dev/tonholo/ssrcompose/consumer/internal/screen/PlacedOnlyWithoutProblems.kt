package dev.tonholo.ssrcompose.consumer.internal.screen

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import dev.tonholo.ssrcompose.consumer.internal.document.AppliedDocument

/** Keeps content with a reported problem off the screen in the frame that composed it. */
internal fun Modifier.placedOnlyWithoutProblems(
    problems: PlacedProblems,
    applied: AppliedDocument,
): Modifier = this then Modifier.layout { measurable, constraints ->
    val placeable = measurable.measure(constraints = constraints)
    layout(width = placeable.width, height = placeable.height) {
        if (problems.firstComponent(document = applied.document) == null) placeable.place(x = 0, y = 0)
    }
}
