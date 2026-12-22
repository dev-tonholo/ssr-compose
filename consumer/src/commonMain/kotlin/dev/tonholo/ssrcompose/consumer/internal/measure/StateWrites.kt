package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.runtime.snapshots.Snapshot

/**
 * The distinct states written while [block] runs, at most [limit] of them.
 * It also hears the writes of an off-screen composition.
 */
internal suspend fun statesWrittenWhile(limit: Int, block: suspend () -> Unit): List<Any> {
    val written = ArrayList<Any>(limit)
    val observer = Snapshot.registerGlobalWriteObserver { state ->
        if (written.size < limit && written.none { it === state }) written.add(element = state)
    }
    try {
        block()
    } finally {
        observer.dispose()
    }
    return written
}
