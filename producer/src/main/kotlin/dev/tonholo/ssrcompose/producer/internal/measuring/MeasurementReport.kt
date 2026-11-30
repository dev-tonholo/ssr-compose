package dev.tonholo.ssrcompose.producer.internal.measuring

import dev.tonholo.ssrcompose.core.document.Measurement

/** The [components] the device measured in the document it holds at [revision]. */
internal data class MeasurementReport(val revision: Long, val components: List<Measurement>)
