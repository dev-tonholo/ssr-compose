package dev.tonholo.ssrcompose.producer.testing

import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.SlotSpace

/** A report that gives [size] and [slots], in pixels, to a hole of a scene of density 1. */
internal fun reportAtDensityOne(size: IntSize, slots: Map<String, Constraints> = emptyMap()): Measurement = Measurement(
    id = 0,
    width = size.width.toFloat(),
    height = size.height.toFloat(),
    slots = slots.mapValues { [_, space] ->
        SlotSpace(
            minWidth = space.minWidth.toFloat(),
            maxWidth = space.maxWidth.takeIf { space.hasBoundedWidth }?.toFloat(),
            minHeight = space.minHeight.toFloat(),
            maxHeight = space.maxHeight.takeIf { space.hasBoundedHeight }?.toFloat(),
        )
    },
)
