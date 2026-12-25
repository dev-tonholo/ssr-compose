package dev.tonholo.ssrcompose.producer.load

/** A screen of the load test, registered by [label]. */
internal enum class LoadScreen(val label: String) {
    Rows(label = "rows"),
    Rows1000(label = "rows-1000"),
    Empty(label = "empty"),
}
