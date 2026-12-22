package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.runtime.Composable
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.util.fastForEach

/** About 4 MB of layers at 8.2 KB each, the most one scroll may add. */
internal const val MAX_ROW_LAYERS = 480

/** The layers one scroll draws its near rows in, each moved from a row that left to a row that entered. */
internal class RowLayers(private val context: GraphicsContext) : RememberObserver {
    private val all = ArrayList<RowLayer>()
    private val free = ArrayList<RowLayer>()
    private var pass = 0

    fun beginPass() {
        pass += 1
    }

    fun keep(row: ChildSlot) {
        row.layer?.pass = pass
    }

    fun takeBackFromLeftRows() {
        all.fastForEach { layer ->
            val row = layer.row
            if (row != null && layer.pass != pass) {
                row.layer = null
                layer.row = null
                free.add(layer)
            }
        }
    }

    /** The layer [row] holds or is now given, or null when [MAX_ROW_LAYERS] rows hold one. */
    fun layerOf(row: ChildSlot): GraphicsLayer? {
        val layer = row.layer ?: freeLayer()?.also { taken ->
            taken.row = row
            taken.pass = pass
            row.layer = taken
        }
        return layer?.graphics
    }

    override fun onRemembered() = Unit

    override fun onForgotten() = release()

    override fun onAbandoned() = release()

    private fun freeLayer(): RowLayer? = free.removeLastOrNull() ?: newLayer()

    private fun newLayer(): RowLayer? = if (all.size < MAX_ROW_LAYERS) {
        RowLayer(graphics = context.createGraphicsLayer()).also { layer -> all.add(layer) }
    } else {
        null
    }

    private fun release() {
        all.fastForEach { layer ->
            layer.row?.layer = null
            context.releaseGraphicsLayer(layer = layer.graphics)
        }
        all.clear()
        free.clear()
    }
}

/** One layer of a [RowLayers], the row that holds it, and the last pass in which that row was near. */
internal class RowLayer(val graphics: GraphicsLayer) {
    var row: ChildSlot? = null
    var pass = 0
}

@Composable
internal fun rememberRowLayers(): RowLayers {
    val context = LocalGraphicsContext.current
    return remember(context) { RowLayers(context = context) }
}
