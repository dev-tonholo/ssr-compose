package dev.tonholo.ssrcompose.producer.internal.scene

import androidx.compose.runtime.snapshots.MutableSnapshot
import androidx.compose.runtime.snapshots.ObserverHandle
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.snapshots.StateObject
import androidx.compose.runtime.snapshots.writable
import kotlinx.collections.immutable.PersistentSet
import kotlinx.collections.immutable.persistentHashSetOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * Announces again the states written while a scene step is open, so Compose also invalidates the scopes that first
 * read them after the original notification. A composition step announces only the states it read.
 * Assumes the single scene thread (ADR 0021).
 */
internal class StaleReadTracker(
    registerApplyObserver: ((Set<Any>, Snapshot) -> Unit) -> ObserverHandle = { observer ->
        Snapshot.registerApplyObserver(observer = observer)
    },
    private val takeMutableSnapshot: () -> MutableSnapshot = { Snapshot.takeMutableSnapshot() },
) : AutoCloseable {
    @Volatile
    private var step: OpenStep? = null

    private val staleReads = mutableSetOf<StateObject>()
    private val readObserver: (Any) -> Unit = ::onRead
    private val applyHandle = registerApplyObserver(::onApply)

    internal val heldWriteCount: Int get() = step?.written?.value?.size ?: 0

    /** Runs [block] inside a tracked composition step and re-announces any state both written and read during it. */
    fun <T> trackStep(block: () -> T): T {
        openStep(requireRead = true)
        var completed = false
        try {
            return Snapshot.observe(readObserver = readObserver, block = block).also {
                completed = true
            }
        } finally {
            closeStep(touch = completed)
        }
    }

    /** Runs [block] as a layout step, so a screen does not keep the old value of a state another thread writes. */
    fun <T> trackLayoutStep(block: () -> T): T {
        openStep(requireRead = false)
        var completed = false
        try {
            return block().also { completed = true }
        } finally {
            closeStep(touch = completed)
        }
    }

    override fun close() {
        applyHandle.dispose()
    }

    private fun openStep(requireRead: Boolean) {
        staleReads.clear()
        step = OpenStep(requireRead = requireRead)
    }

    private fun closeStep(touch: Boolean) {
        val closed = step
        step = null
        if (touch && closed != null) {
            val toTouch = if (closed.requireRead) staleReads else closed.written.value
            announce(states = toTouch)
        }
        staleReads.clear()
    }

    private fun onApply(changed: Set<Any>, ignoredSnapshot: Snapshot) {
        val open = step ?: return
        if (!open.requireRead && Thread.currentThread() === open.thread) return
        open.written.update { states -> states.addingAll(changed.filterIsInstance<StateObject>()) }
    }

    private fun onRead(state: Any) {
        val states = step?.written?.value ?: return
        if (state is StateObject && state in states) {
            staleReads.add(state)
        }
    }

    private fun announce(states: Set<StateObject>) {
        if (states.isEmpty()) return
        if (!touch(states = states) && states.size > 1) {
            states.forEach { state -> touch(states = setOf(state)) }
        }
    }

    private fun touch(states: Set<StateObject>): Boolean {
        val snapshot = takeMutableSnapshot()
        try {
            snapshot.enter<Unit> {
                states.forEach { state -> state.firstStateRecord.writable(state) {} }
            }
            return snapshot.apply().succeeded
        } finally {
            snapshot.dispose()
        }
    }

    private class OpenStep(val requireRead: Boolean) {
        val thread: Thread = Thread.currentThread()
        val written = MutableStateFlow<PersistentSet<StateObject>>(value = persistentHashSetOf())
    }

    companion object {
        val shared: StaleReadTracker = StaleReadTracker()
    }
}
