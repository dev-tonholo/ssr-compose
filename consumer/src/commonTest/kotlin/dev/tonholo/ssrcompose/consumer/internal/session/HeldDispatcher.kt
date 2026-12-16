package dev.tonholo.ssrcompose.consumer.internal.session

import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable

/** Runs work at once, except between [hold] and [release], when the work waits. */
internal class HeldDispatcher : CoroutineDispatcher() {
    private val waiting = mutableListOf<Runnable>()
    private var holding = false

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        if (holding) waiting += block else block.run()
    }

    fun hold() {
        holding = true
    }

    fun releaseNext(): Boolean {
        val next = waiting.removeFirstOrNull() ?: return false
        next.run()
        return true
    }

    fun release() {
        holding = false
        val released = waiting.toList()
        waiting.clear()
        released.forEach { block -> block.run() }
    }
}
