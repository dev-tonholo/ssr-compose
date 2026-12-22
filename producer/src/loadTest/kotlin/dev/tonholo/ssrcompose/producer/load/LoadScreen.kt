package dev.tonholo.ssrcompose.producer.load

/** A screen of the load test, registered by [label]. */
internal enum class LoadScreen(val label: String) {
    Rows(label = "rows"),
    Empty(label = "empty"),
}
