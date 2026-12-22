package dev.tonholo.ssrcompose.producer.load

import java.lang.management.ManagementFactory
import kotlin.time.Duration
import kotlin.time.Duration.Companion.nanoseconds
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** The processor time that the fake apps of a run have spent answering. */
internal class ClientTime {
    private val nanos = MutableStateFlow(value = 0L)
    private val threads = ManagementFactory.getThreadMXBean()

    val spent: Duration get() = nanos.value.nanoseconds

    /** Adds the processor time of [block], which must not suspend. */
    inline fun <T> measured(block: () -> T): T {
        val start = now()
        try {
            return block()
        } finally {
            add(amount = now() - start)
        }
    }

    fun now(): Long = threads.currentThreadCpuTime

    fun add(amount: Long) {
        nanos.update { it + amount }
    }
}
