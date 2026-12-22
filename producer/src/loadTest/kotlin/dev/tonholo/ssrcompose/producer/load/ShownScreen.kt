package dev.tonholo.ssrcompose.producer.load

import kotlin.time.ComparableTimeMark

/** A screen a fake app got at [arrived], as the [texts] of its document in order. */
internal data class ShownScreen(val revision: Long, val texts: List<String>, val arrived: ComparableTimeMark)
