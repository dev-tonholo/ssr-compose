package dev.tonholo.ssrcompose.producer.load

import kotlinx.coroutines.flow.MutableStateFlow

/** The first thing that went wrong in a run. One is enough to end it. */
internal class Problems {
    private val found = MutableStateFlow<String?>(value = null)

    val first: String? get() = found.value

    fun report(problem: String) {
        found.compareAndSet(expect = null, update = problem)
    }
}
