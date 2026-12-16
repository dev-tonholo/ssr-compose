package dev.tonholo.ssrcompose.consumer.internal.session

import androidx.annotation.MainThread
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update

/**
 * Numbers what a queue is given, and tracks how far it got sending or dropping it. Use it on the main thread.
 *
 * A number is settled when everything up to it was sent or dropped.
 */
@MainThread
internal class QueueProgress {
    var queued = 0L
        private set

    private val settled = MutableStateFlow(value = 0L)
    private var lastNotSent = 0L

    val settledThrough: Long get() = settled.value

    /** Numbers one more item, and returns its number. */
    fun enqueue(): Long = ++queued

    /** Settles everything up to [number], sent or dropped. */
    fun settle(number: Long) {
        settled.update { current -> maxOf(current, number) }
    }

    /** Drops everything up to [number] without sending it, and settles it. */
    fun drop(number: Long) {
        if (number > settledThrough) markNotSent(number = number)
        settle(number = number)
    }

    @PublishedApi
    internal fun markNotSent(number: Long) {
        lastNotSent = maxOf(lastNotSent, number)
    }

    /**
     * Waits until everything queued so far is settled, and returns whether every waited item after [since] was sent.
     * What is queued afterwards is not waited for.
     */
    suspend fun awaitSettled(since: Long = settledThrough): Boolean {
        val queuedBefore = queued
        settled.first { current -> current >= queuedBefore }
        return lastNotSent <= since
    }

    /** Runs [send], and settles everything up to [number] once it ends, recording failure if it did not complete. */
    suspend inline fun settlingAfter(number: Long, send: () -> Unit) {
        var succeeded = false
        try {
            send()
            succeeded = true
        } finally {
            if (!succeeded) markNotSent(number = number)
            settle(number = number)
        }
    }
}
