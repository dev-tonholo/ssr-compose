package dev.tonholo.ssrcompose.consumer.internal.session

import androidx.annotation.AnyThread
import androidx.annotation.MainThread
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update

/**
 * Numbers what a queue is given, and tracks how far it got sending or dropping it. Use it on the main thread, except
 * [settle] and [settlingAfter], which any thread may call.
 *
 * A number is settled when everything up to it was sent or dropped.
 */
@MainThread
internal class QueueProgress {
    var queued = 0L
        private set

    private val settled = MutableStateFlow(value = 0L)

    val settledThrough: Long get() = settled.value

    /** Numbers one more item, and returns its number. */
    fun enqueue(): Long = ++queued

    /** Settles everything up to [number], sent or dropped. */
    @AnyThread
    fun settle(number: Long) {
        settled.update { current -> maxOf(current, number) }
    }

    /** Waits until everything queued so far is settled. What is queued afterwards is not waited for. */
    suspend fun awaitSettled() {
        val queuedBefore = queued
        settled.first { current -> current >= queuedBefore }
    }

    /** Runs [send], and settles everything up to [number] once it ends, whether it completed or not. */
    @AnyThread
    suspend inline fun settlingAfter(number: Long, send: () -> Unit) {
        try {
            send()
        } finally {
            settle(number = number)
        }
    }
}
