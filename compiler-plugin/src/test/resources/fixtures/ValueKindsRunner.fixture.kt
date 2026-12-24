@file:JvmName("ValueKindsRunner")

package app.caller

import app.bridge.kinds.NullableScalars
import app.bridge.kinds.OptionalScalars
import app.bridge.kinds.Scalars
import dev.tonholo.ssrcompose.core.data.DataValue

fun requiredScalars(): List<Pair<String, DataValue>> = composedValues {
    Scalars(title = "Order", count = 42L, ratio = 1.5, enabled = true)
}

fun nullScalars(): List<Pair<String, DataValue>> = composedValues {
    NullableScalars(title = null, count = null, ratio = null, enabled = null)
}

fun passedNullableScalars(): List<Pair<String, DataValue>> = composedValues {
    NullableScalars(title = "Order", count = 7L, ratio = 2.5, enabled = false)
}

fun leftOutScalars(): List<Pair<String, DataValue>> = composedValues {
    OptionalScalars()
}

fun passedOptionalScalars(): List<Pair<String, DataValue>> = composedValues {
    OptionalScalars(title = "Order", count = 7L, ratio = 2.5, enabled = false)
}
