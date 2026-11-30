package dev.tonholo.ssrcompose.producer.internal.measuring

import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.producer.internal.hole.HoleMeasurement
import kotlin.math.roundToInt

/** This measurement in whole pixels at [density], as a hole holds it. */
internal fun Measurement.toHoleMeasurement(density: Density): HoleMeasurement = HoleMeasurement(
    size = IntSize(width = width.toPixels(density = density), height = height.toPixels(density = density)),
    slots = slots.mapValues { (_, space) -> space.toConstraints(density = density) },
)

private fun SlotSpace.toConstraints(density: Density): Constraints = Constraints(
    minWidth = minWidth.toPixels(density = density),
    maxWidth = maxWidth?.toPixels(density = density) ?: Constraints.Infinity,
    minHeight = minHeight.toPixels(density = density),
    maxHeight = maxHeight?.toPixels(density = density) ?: Constraints.Infinity,
)

private fun Float.toPixels(density: Density): Int = (this * density.density).roundToInt()
