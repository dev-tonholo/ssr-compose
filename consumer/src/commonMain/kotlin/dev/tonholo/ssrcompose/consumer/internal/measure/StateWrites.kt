package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.runtime.snapshots.Snapshot
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlinx.collections.immutable.PersistentSet
import kotlinx.collections.immutable.persistentSetOf

/**
 * The distinct states written while [block] runs, at most [limit] of them.
 * It leaves out those that [StateWrites.composing] drops.
 * It also hears the writes of an off-screen composition, and those of a mutable snapshot when it is applied.
 */
internal suspend fun statesWrittenWhile(limit: Int, block: suspend StateWrites.() -> Unit): List<Any> {
    val written = StateWrites(limit = limit)
    val writes = Snapshot.registerGlobalWriteObserver { state -> written.heardWrite(state = state) }
    val applies = Snapshot.registerApplyObserver { states, _ ->
        states.forEach { state -> written.heardApply(state = state) }
    }
    try {
        written.block()
    } finally {
        applies.dispose()
        writes.dispose()
    }
    return written.states
}

@OptIn(ExperimentalAtomicApi::class)
internal class StateWrites(private val limit: Int) {
    private val written = AtomicReference<List<Any>>(value = emptyList())
    private val writtenByComposition = AtomicReference<PersistentSet<Any>>(value = persistentSetOf())

    val states: List<Any> get() = written.load()

    fun heardWrite(state: Any) {
        if (state !in writtenByComposition.load()) heardApply(state = state)
    }

    fun heardApply(state: Any) = written.add(state = state, limit = limit)

    /**
     * Runs a first composition, and drops each state it both creates and writes, unless the composition [isRead] it.
     * No size can be older than such a write. A later write of the same state counts.
     * When a snapshot is applied, it announces the states it changed, but not those it created.
     */
    fun <T> composing(isRead: (state: Any) -> Boolean, compose: () -> T): T {
        lateinit var outside: Snapshot
        val result = Snapshot.observe(
            writeObserver = { state ->
                if (Snapshot.current !== outside) writtenByComposition.add(state = state)
            },
        ) {
            outside = Snapshot.current
            compose()
        }
        writtenByComposition.exchange(newValue = persistentSetOf())
            .filter(predicate = isRead)
            .forEach(action = ::heardApply)
        return result
    }
}

@OptIn(ExperimentalAtomicApi::class)
private tailrec fun AtomicReference<List<Any>>.add(state: Any, limit: Int) {
    val current = load()
    if (current.size >= limit || current.any { it === state }) return
    if (!compareAndSet(expectedValue = current, newValue = current + state)) add(state = state, limit = limit)
}

@OptIn(ExperimentalAtomicApi::class)
private tailrec fun AtomicReference<PersistentSet<Any>>.add(state: Any) {
    val current = load()
    if (!compareAndSet(expectedValue = current, newValue = current.adding(element = state))) add(state = state)
}
