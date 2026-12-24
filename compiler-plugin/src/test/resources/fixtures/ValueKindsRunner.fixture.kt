@file:JvmName("ValueKindsRunner")

package app.caller

import app.bridge.kinds.EveryKind
import app.bridge.kinds.NullableKinds
import app.bridge.kinds.OptionalKinds
import dev.tonholo.ssrcompose.core.data.DataValue

private const val LONG_LIST_SIZE = 1_000

fun requiredKinds(): List<Pair<String, DataValue>> = composedValues {
    EveryKind(
        title = "Order",
        count = 42L,
        ratio = 1.5,
        enabled = true,
        names = listOf("first", "second"),
        counts = listOf(2L, 1L),
        ratios = listOf(0.5, 0.25),
        flags = listOf(true, false),
    )
}

fun emptyAndLongLists(): List<Pair<String, DataValue>> = composedValues {
    EveryKind(
        title = "Order",
        count = 42L,
        ratio = 1.5,
        enabled = true,
        names = emptyList(),
        counts = List(LONG_LIST_SIZE) { index -> index.toLong() },
        ratios = emptyList(),
        flags = List(LONG_LIST_SIZE) { index -> index % 2 == 0 },
    )
}

fun nullKinds(): List<Pair<String, DataValue>> = composedValues {
    NullableKinds(
        title = null,
        count = null,
        ratio = null,
        enabled = null,
        names = null,
        counts = null,
        ratios = null,
        flags = null,
    )
}

fun passedNullableKinds(): List<Pair<String, DataValue>> = composedValues {
    NullableKinds(
        title = "Order",
        count = 7L,
        ratio = 2.5,
        enabled = false,
        names = listOf("first"),
        counts = listOf(3L),
        ratios = listOf(0.5),
        flags = listOf(true),
    )
}

fun leftOutKinds(): List<Pair<String, DataValue>> = composedValues {
    OptionalKinds()
}

fun passedOptionalKinds(): List<Pair<String, DataValue>> = composedValues {
    OptionalKinds(
        title = "Order",
        count = 7L,
        ratio = 2.5,
        enabled = false,
        names = listOf("first"),
        counts = listOf(3L),
        ratios = listOf(0.5),
        flags = listOf(true),
    )
}
