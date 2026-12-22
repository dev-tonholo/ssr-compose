package dev.tonholo.ssrcompose.producer.load

/** A screen a fake app got, as the [texts] of its document in order. */
internal data class ShownScreen(val revision: Long, val texts: List<String>)
