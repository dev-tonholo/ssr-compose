package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.core.document.Decoration

/** Draws the background and the border of [decoration] behind the content, in its shape. */
internal fun Modifier.decorated(decoration: Decoration?): Modifier {
    if (decoration == null) return this
    val shape = decoration.shape.toShape()
    val background = decoration.background
        ?.let { color -> Modifier.background(color = color.toColor(), shape = shape) }
        ?: Modifier
    val border = decoration.border
        ?.let { border -> Modifier.border(width = border.width.dp, color = border.color.toColor(), shape = shape) }
        ?: Modifier
    return then(other = background).then(other = border)
}

private fun Decoration.Shape.toShape(): Shape = when (this) {
    Decoration.Shape.Rectangle -> RectangleShape
    is Decoration.Shape.Rounded -> RoundedCornerShape(
        topStart = topStart.dp,
        topEnd = topEnd.dp,
        bottomEnd = bottomEnd.dp,
        bottomStart = bottomStart.dp,
    )
}
