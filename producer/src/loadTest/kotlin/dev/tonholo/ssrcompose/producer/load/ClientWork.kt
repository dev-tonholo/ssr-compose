package dev.tonholo.ssrcompose.producer.load

import java.lang.management.ManagementFactory
import kotlin.time.Duration
import kotlin.time.Duration.Companion.nanoseconds
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** The frames that the fake apps of a run have been sent, and the processor time they spent answering them. */
internal class ClientWork {
    private val nanos = MutableStateFlow(value = 0L)
    private val sent = MutableStateFlow(value = 0)
    private val threads = ManagementFactory.getThreadMXBean()

    val spent: Duration get() = nanos.value.nanoseconds

    val frames: Int get() = sent.value

    /** Counts one frame and adds the processor time of [block], which answers it and must not suspend. */
    inline fun <T> measured(block: () -> T): T {
        val start = now()
        count()
        try {
            return block()
        } finally {
            add(amount = now() - start)
        }
    }

    fun now(): Long = threads.currentThreadCpuTime

    fun count() {
        sent.update { it + 1 }
    }

    fun add(amount: Long) {
        nanos.update { it + amount }
    }
}
