package dev.tonholo.ssrcompose.contracttests

import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Posts work to [delegate] and counts it, so that a test can wait for the next work and not for a time. */
internal class CountingDispatcher(private val delegate: CoroutineDispatcher) : CoroutineDispatcher() {
    private val count = MutableStateFlow(value = 0)

    val posted: StateFlow<Int> = count.asStateFlow()

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        delegate.dispatch(context = context, block = block)
        count.update { posted -> posted + 1 }
    }
}
