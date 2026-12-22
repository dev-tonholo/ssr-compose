package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.runtime.snapshots.Snapshot
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

/**
 * The distinct states whose writes are announced while [block] runs, at most [limit] of them.
 * It also hears the writes of an off-screen composition, and those of a mutable snapshot when it is applied.
 * Another thread can apply a snapshot and announce it only after [block] has ended, so an empty result does not prove
 * that nothing changed.
 */
@OptIn(ExperimentalAtomicApi::class)
internal suspend fun statesWrittenWhile(limit: Int, block: suspend () -> Unit): List<Any> {
    val written = AtomicReference<List<Any>>(value = emptyList())
    val writes = Snapshot.registerGlobalWriteObserver { state -> written.add(state = state, limit = limit) }
    val applies = Snapshot.registerApplyObserver { states, _ ->
        for (state in states) {
            if (written.load().size >= limit) break
            written.add(state = state, limit = limit)
        }
    }
    try {
        block()
    } finally {
        applies.dispose()
        writes.dispose()
    }
    return written.load()
}

@OptIn(ExperimentalAtomicApi::class)
private tailrec fun AtomicReference<List<Any>>.add(state: Any, limit: Int) {
    val current = load()
    if (current.size >= limit || current.any { it === state }) return
    if (!compareAndSet(expectedValue = current, newValue = current + state)) add(state = state, limit = limit)
}
