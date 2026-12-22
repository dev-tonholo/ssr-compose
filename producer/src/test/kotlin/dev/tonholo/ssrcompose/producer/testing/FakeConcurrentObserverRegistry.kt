package dev.tonholo.ssrcompose.producer.testing

import androidx.compose.runtime.snapshots.ObserverHandle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet

/** Like [FakeObserverRegistry], for observers registered and disposed from several threads at once. */
internal class FakeConcurrentObserverRegistry<Observer> {
    private val current = MutableStateFlow(0)
    private val highest = MutableStateFlow(0)

    val active: Int get() = current.value
    val mostActive: Int get() = highest.value

    val register: (Observer) -> ObserverHandle = {
        val now = current.updateAndGet { it + 1 }
        highest.update { maxOf(it, now) }
        Thread.yield()
        ObserverHandle { current.update { it - 1 } }
    }
}
