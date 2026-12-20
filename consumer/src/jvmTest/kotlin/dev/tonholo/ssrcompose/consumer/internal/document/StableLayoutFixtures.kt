package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.roundToIntRect
import dev.tonholo.ssrcompose.core.document.DocumentNode

internal const val THOUSAND_ROWS = 1_000
internal const val FIRST_SHOWN_REVISION = 1L
internal const val SECOND_SHOWN_REVISION = 2L
internal const val TRIO_CONTAINER_WIDTH_DP = 300f
internal const val TRIO_CONTAINER_HEIGHT_DP = 100f
internal const val TRIO_BOX_WIDTH_DP = 40f
internal const val TRIO_BOX_HEIGHT_DP = 30f
internal const val TRIO_FIRST_ID = 1
internal const val TRIO_MIDDLE_ID = 2
internal const val TRIO_LAST_ID = 3
internal const val TRIO_FIRST_X_DP = 0f
internal const val TRIO_MIDDLE_X_DP = 50f
internal const val TRIO_LAST_X_DP = 100f

/** An empty box of [width] by [height] dp at [x], [y] = 0. */
internal fun trioBox(id: Int, x: Float, width: Float = TRIO_BOX_WIDTH_DP, height: Float = TRIO_BOX_HEIGHT_DP) =
    DocumentNode.Box(id = id, x = x, y = 0f, width = width, height = height, children = emptyList())

/** Three boxes in a row, whose middle one can be moved or resized. */
internal fun trio(
    middleX: Float = TRIO_MIDDLE_X_DP,
    middleWidth: Float = TRIO_BOX_WIDTH_DP,
    middleHeight: Float = TRIO_BOX_HEIGHT_DP,
) = listOf(
    trioBox(id = TRIO_FIRST_ID, x = TRIO_FIRST_X_DP),
    trioBox(id = TRIO_MIDDLE_ID, x = middleX, width = middleWidth, height = middleHeight),
    trioBox(id = TRIO_LAST_ID, x = TRIO_LAST_X_DP),
)

/** Draws each node as an empty [NodeBox] and records where Compose put it, by node id. */
internal class BoundsRecordingDrawing(private val bounds: MutableMap<Int, IntRect>) : NodeDrawing {
    @Composable
    override fun Draw(node: DocumentNode) {
        NodeBox(
            modifier = Modifier.onGloballyPositioned { coordinates ->
                bounds[node.id] = coordinates.boundsInRoot().roundToIntRect()
            },
        ) {}
    }
}
