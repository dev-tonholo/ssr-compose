package dev.tonholo.ssrcompose.producer.internal.measuring

import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.producer.internal.hole.HoleMeasurement
import kotlin.math.roundToInt

/**
 * This measurement in whole pixels at [density], as a hole holds it, or null when Compose cannot hold its size, as
 * fixed constraints, or one of its slot spaces. Both come from the device, and a layout that builds such constraints
 * throws.
 */
internal fun Measurement.toHoleMeasurementOrNull(density: Density): HoleMeasurement? {
    val size = IntSize(width = width.toPixels(density = density), height = height.toPixels(density = density))
    val spaces = slots.mapValues { (_, space) -> space.toConstraintsOrNull(density = density) ?: return null }
    val fixedSize = constraintsOrNull(
        minWidth = size.width,
        maxWidth = size.width,
        minHeight = size.height,
        maxHeight = size.height,
    )
    return fixedSize?.let { HoleMeasurement(size = size, slots = spaces) }
}

private fun SlotSpace.toConstraintsOrNull(density: Density): Constraints? = constraintsOrNull(
    minWidth = minWidth.toPixels(density = density),
    maxWidth = maxWidth?.toPixels(density = density) ?: Constraints.Infinity,
    minHeight = minHeight.toPixels(density = density),
    maxHeight = maxHeight?.toPixels(density = density) ?: Constraints.Infinity,
)

/** These sides in pixels as constraints, or null when Compose cannot hold them all together. */
private fun constraintsOrNull(minWidth: Int, maxWidth: Int, minHeight: Int, maxHeight: Int): Constraints? {
    val fitted = Constraints.fitPrioritizingWidth(
        minWidth = minWidth,
        maxWidth = maxWidth,
        minHeight = minHeight,
        maxHeight = maxHeight,
    )
    return fitted.takeIf {
        it.minWidth == minWidth && it.maxWidth == maxWidth &&
            it.minHeight == minHeight && it.maxHeight == maxHeight
    }
}

private fun Float.toPixels(density: Density): Int = (this * density.density).roundToInt()
