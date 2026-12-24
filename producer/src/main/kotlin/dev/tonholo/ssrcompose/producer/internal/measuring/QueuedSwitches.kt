package dev.tonholo.ssrcompose.producer.internal.measuring

import kotlinx.collections.immutable.PersistentMap
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update

/** The latest variant queued for each switcher id, from any thread to the scene thread. */
internal class QueuedSwitches(private val onQueued: () -> Unit) {
    private val latest = MutableStateFlow<PersistentMap<Int, Int>>(value = persistentMapOf())

    fun offer(switcher: Int, variant: Int) {
        latest.update { queued -> queued.putting(key = switcher, value = variant) }
        onQueued()
    }

    /** Takes what is queued, as the variant of each switcher id. */
    fun take(): Map<Int, Int> = latest.getAndUpdate { persistentMapOf() }
}
