package dev.tonholo.ssrcompose.producer.internal.hole

import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth

/**
 * Measure policy for a [HoleLayout] that measures slot children in their reported space, or within the hole's
 * maximum constraints with unbounded sides replaced by [sceneSize]. The hole's report is turned into pixels at
 * [sceneDensity].
 */
internal class HoleMeasurePolicy(
    private val hole: ComponentHole,
    private val sceneSize: IntSize,
    private val sceneDensity: Density,
) : MeasurePolicy {
    override fun MeasureScope.measure(
        measurables: List<Measurable>,
        constraints: Constraints,
    ): MeasureResult {
        hole.recordMeasure(isLookingAhead = isLookingAhead)
        hole.constraints = constraints
        val currentMeasurement = hole.measurement?.toHoleMeasurementOrNull(density = sceneDensity)
        hole.usedMeasurement = currentMeasurement != null
        val fallbackConstraints = fallbackSlotConstraints(constraints = constraints)
        val slotPlaceables = measurables.map { measurable ->
            val slotName = measurable.layoutId as? String
            val slotConstraints = slotName?.let { currentMeasurement?.slots?.get(key = it) } ?: fallbackConstraints
            measurable.measure(constraints = slotConstraints)
        }
        val width = currentMeasurement?.let { constraints.constrainWidth(width = it.size.width) }
            ?: constraints.minWidth
        val height = currentMeasurement?.let { constraints.constrainHeight(height = it.size.height) }
            ?: constraints.minHeight
        return layout(width = width, height = height) {
            slotPlaceables.forEach { placeable -> placeable.place(x = 0, y = 0) }
        }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(
        measurables: List<IntrinsicMeasurable>,
        height: Int,
    ): Int = recordIntrinsicsAsked()

    override fun IntrinsicMeasureScope.minIntrinsicHeight(
        measurables: List<IntrinsicMeasurable>,
        width: Int,
    ): Int = recordIntrinsicsAsked()

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(
        measurables: List<IntrinsicMeasurable>,
        height: Int,
    ): Int = recordIntrinsicsAsked()

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(
        measurables: List<IntrinsicMeasurable>,
        width: Int,
    ): Int = recordIntrinsicsAsked()

    private fun recordIntrinsicsAsked(): Int {
        hole.recordIntrinsicQuery()
        return 0
    }

    private fun fallbackSlotConstraints(constraints: Constraints): Constraints = Constraints(
        minWidth = 0,
        maxWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else sceneSize.width,
        minHeight = 0,
        maxHeight = if (constraints.hasBoundedHeight) constraints.maxHeight else sceneSize.height,
    )
}
