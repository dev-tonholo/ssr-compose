package dev.tonholo.ssrcompose.producer.internal.scene

import androidx.compose.runtime.snapshots.MutableSnapshot
import androidx.compose.runtime.snapshots.ObserverHandle
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.snapshots.StateObject
import androidx.compose.runtime.snapshots.writable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference

/**
 * Tracks state objects written while a scene step is open and re-announces any that were read in that step so
 * Compose invalidates scopes whose first composition read happened after the original apply notification.
 * Assumes the single scene thread (ADR 0021).
 */
internal class StaleReadTracker(
    registerApplyObserver: ((Set<Any>, Snapshot) -> Unit) -> ObserverHandle = { observer ->
        Snapshot.registerApplyObserver(observer = observer)
    },
    private val takeMutableSnapshot: () -> MutableSnapshot = { Snapshot.takeMutableSnapshot() },
) : AutoCloseable {
    @Volatile
    private var hasWrites = false

    @Volatile
    private var requireRead = true

    @Volatile
    private var stepThread: Thread? = null

    private val activeWritten = AtomicReference<MutableSet<StateObject>?>(null)
    private val staleReads = mutableSetOf<StateObject>()
    private val ownWrites = mutableSetOf<StateObject>()
    private val readObserver: (Any) -> Unit = ::onRead
    private val writeObserver: (Any) -> Unit = ::onOwnWrite
    private val applyHandle = registerApplyObserver(::onApply)

    internal val heldWriteCount: Int get() = activeWritten.get()?.size ?: 0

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

    /**
     * Runs [block] inside a tracked layout step and re-announces any state written by another thread while it was
     * open, without a read check, so subcompositions running under `withoutReadObservation` still see the write.
     */
    fun <T> trackLayoutStep(block: () -> T): T {
        openStep(requireRead = false)
        var completed = false
        try {
            return Snapshot.observe(writeObserver = writeObserver, block = block).also {
                completed = true
            }
        } finally {
            closeStep(touch = completed)
        }
    }

    override fun close() {
        applyHandle.dispose()
    }

    private fun openStep(requireRead: Boolean) {
        hasWrites = false
        staleReads.clear()
        ownWrites.clear()
        this.requireRead = requireRead
        stepThread = Thread.currentThread()
        activeWritten.set(OpenMarker())
    }

    private fun closeStep(touch: Boolean) {
        val written = activeWritten.getAndSet(null)
        stepThread = null
        hasWrites = false
        if (touch && written != null && written !is OpenMarker) {
            val toTouch = if (requireRead) staleReads else written
            touchStates(states = toTouch, excluded = ownWrites)
        }
        staleReads.clear()
        ownWrites.clear()
    }

    private fun onApply(changed: Set<Any>, ignoredSnapshot: Snapshot) {
        val written = activeWriteSet() ?: return
        if (!requireRead && Thread.currentThread() === stepThread) return
        for (item in changed) {
            if (item is StateObject) {
                written.add(item)
                hasWrites = true
            }
        }
    }

    private fun activeWriteSet(): MutableSet<StateObject>? {
        val current = activeWritten.get()
        return when {
            current == null -> null
            current !is OpenMarker -> current
            else -> {
                val created = ConcurrentHashMap.newKeySet<StateObject>()
                if (activeWritten.compareAndSet(current, created)) {
                    created
                } else {
                    activeWritten.get()?.takeIf { it !is OpenMarker }
                }
            }
        }
    }

    private fun onRead(state: Any) {
        if (!hasWrites) return
        val written = activeWritten.get() ?: return
        if (state is StateObject && state in written) {
            staleReads.add(state)
        }
    }

    private fun onOwnWrite(state: Any) {
        if (state is StateObject) {
            ownWrites.add(state)
        }
    }

    private fun touchStates(states: Collection<StateObject>, excluded: Set<StateObject>) {
        if (states.isEmpty()) return
        for (state in states) {
            if (state !in excluded) {
                touch(state = state)
            }
        }
    }

    private fun touch(state: StateObject) {
        val snapshot = takeMutableSnapshot()
        try {
            snapshot.enter<Unit> {
                state.firstStateRecord.writable(state) {}
            }
            snapshot.apply()
        } finally {
            snapshot.dispose()
        }
    }

    private class OpenMarker : AbstractMutableSet<StateObject>() {
        override val size: Int = 0
        override fun add(element: StateObject): Boolean = false
        override fun iterator(): MutableIterator<StateObject> = EmptyMutableIterator
    }

    private object EmptyMutableIterator : MutableIterator<StateObject> {
        override fun hasNext(): Boolean = false
        override fun next(): StateObject = throw NoSuchElementException()
        override fun remove() = Unit
    }

    companion object {
        val shared: StaleReadTracker = StaleReadTracker()
    }
}
