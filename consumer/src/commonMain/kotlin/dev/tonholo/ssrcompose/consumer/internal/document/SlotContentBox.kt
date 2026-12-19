package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.currentCompositionLocalContext
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEach
import androidx.compose.ui.util.fastMap
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.SlotContent

/**
 * Draws a slot's [content] at its producer-laid-out size coerced into the app's constraints, places it at 0, 0,
 * and reports the incoming constraints to [onMeasured].
 */
@Composable
internal fun SlotContentBox(
    content: SlotContent?,
    onMeasured: (Constraints) -> Unit,
    drawing: NodeDrawing,
    modifier: Modifier = Modifier,
) {
    Layout(
        content = {
            if (content != null && content.nodes.isNotEmpty()) {
                PlacedNodes(
                    nodes = content.nodes,
                    width = content.width,
                    height = content.height,
                    drawing = drawing,
                )
            }
        },
        modifier = modifier,
        measurePolicy = slotContentBoxPolicy(content = content, onMeasured = onMeasured),
    )
}

/**
 * [MeasurePolicy] for [SlotContentBox]. Reports incoming constraints via [onMeasured], measures children under those
 * constraints, and sizes to [content] coerced into the constraints (or the minimum bounds when [content] is null).
 * An intrinsic query answers the size of [content] and reports nothing.
 */
internal fun slotContentBoxPolicy(
    content: SlotContent?,
    onMeasured: (Constraints) -> Unit,
): MeasurePolicy = object : MeasurePolicy {
    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        onMeasured(constraints)
        val placeables = measurables.fastMap { measurable -> measurable.measure(constraints = constraints) }
        val width = content?.let { constraints.constrainWidth(width = it.width.dp.roundToPx()) }
            ?: constraints.minWidth
        val height = content?.let { constraints.constrainHeight(height = it.height.dp.roundToPx()) }
            ?: constraints.minHeight
        return layout(width = width, height = height) {
            placeables.fastForEach { placeable -> placeable.place(x = 0, y = 0) }
        }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        sidePx(side = content?.width)

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        sidePx(side = content?.width)

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        sidePx(side = content?.height)

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        sidePx(side = content?.height)
}

private fun IntrinsicMeasureScope.sidePx(side: Float?): Int = side?.dp?.roundToPx() ?: 0

/** Builds the composable for slot [name] of [slots]. Each place it is composed reports as a [SlotCopy] of its own. */
internal fun slotComposable(name: String, slots: ComponentSlots): @Composable () -> Unit = {
    val host = slots.host
    val copy = remember(slots, name) { slots.newCopy(slot = name) }
    DisposableEffect(host, copy) {
        onDispose { host.slotGone(copy = copy) }
    }
    val context = currentCompositionLocalContext
    SideEffect { host.slotLocalsChanged(copy = copy, context = context) }
    SlotContentBox(
        content = slots.contentOf(name = name),
        onMeasured = { constraints -> host.slotMeasured(copy = copy, constraints = constraints) },
        drawing = remember(host) { SlotChildren(host = host) },
    )
}

private class SlotChildren(private val host: SlotHost) : NodeDrawing {
    @Composable
    override fun Draw(node: DocumentNode) {
        host.SlotNode(node = node)
    }
}
