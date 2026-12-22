package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.unit.IntSize

/** Counts the layers made through it and keeps those not yet released. */
internal class CountingGraphicsContext(private val delegate: GraphicsContext) : GraphicsContext by delegate {
    var created = 0
        private set
    val live = mutableSetOf<GraphicsLayer>()

    override fun createGraphicsLayer(): GraphicsLayer = delegate.createGraphicsLayer().also { layer ->
        created += 1
        live += layer
    }

    override fun releaseGraphicsLayer(layer: GraphicsLayer) {
        live -= layer
        delegate.releaseGraphicsLayer(layer = layer)
    }
}

/** The layer counts of one scene, for the content that [CountingLayers] wraps. */
internal class LayerCounts {
    var context: CountingGraphicsContext? = null
    val created: Int get() = context?.created ?: 0
    val live: Int get() = context?.live?.size ?: 0
    val withDrawing: Int get() = context?.live.orEmpty().count { layer -> layer.size != IntSize.Zero }
}

@Composable
internal fun CountingLayers(counts: LayerCounts, content: @Composable () -> Unit) {
    val delegate = LocalGraphicsContext.current
    val counting = remember(delegate) {
        CountingGraphicsContext(delegate = delegate).also { context -> counts.context = context }
    }
    CompositionLocalProvider(LocalGraphicsContext provides counting, content = content)
}
