package dev.tonholo.ssrcompose.producer.load

import kotlinx.coroutines.flow.MutableStateFlow

/** Keeps the first thing that went wrong in a run. */
internal class Problems {
    private val found = MutableStateFlow<String?>(value = null)

    val first: String? get() = found.value

    fun report(problem: String) {
        found.compareAndSet(expect = null, update = problem)
    }
}
