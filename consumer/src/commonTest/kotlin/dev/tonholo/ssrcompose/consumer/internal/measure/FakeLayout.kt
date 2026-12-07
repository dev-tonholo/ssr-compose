package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection

internal class FakeMeasureScope(density: Float) : MeasureScope, Density by Density(density = density) {
    override val layoutDirection: LayoutDirection = LayoutDirection.Ltr
}

internal class FakePlaceable(
    width: Int,
    height: Int,
    private val onPlaced: () -> Unit = {},
) : Placeable() {
    var placedAt: IntOffset? = null
        private set

    init {
        measuredSize = IntSize(width = width, height = height)
    }

    override fun get(alignmentLine: AlignmentLine): Int = AlignmentLine.Unspecified

    override fun placeAt(position: IntOffset, zIndex: Float, layerBlock: (GraphicsLayerScope.() -> Unit)?) {
        placedAt = position
        onPlaced()
    }
}

internal class FakeMeasurable(
    private val sizeFor: (Constraints) -> IntSize,
) : Measurable {
    val receivedConstraints = mutableListOf<Constraints>()
    val placeables = mutableListOf<FakePlaceable>()

    override val parentData: Any? = null

    override fun measure(constraints: Constraints): Placeable {
        receivedConstraints += constraints
        val size = sizeFor(constraints)
        return FakePlaceable(width = size.width, height = size.height).also { placeable -> placeables += placeable }
    }

    override fun minIntrinsicWidth(height: Int): Int = 0

    override fun maxIntrinsicWidth(height: Int): Int = 0

    override fun minIntrinsicHeight(width: Int): Int = 0

    override fun maxIntrinsicHeight(width: Int): Int = 0
}
