package dev.tonholo.ssrcompose.consumer.testing

import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi

/** How many composable bodies ran, which a skipped composable does not count. */
internal class TraceCount {
    var value = 0
        private set

    fun increment() {
        value += 1
    }

    fun reset() {
        value = 0
    }
}

/** Runs [block] while counting each composable body that starts and whose trace text satisfies [matches]. */
@OptIn(InternalComposeTracingApi::class)
internal fun <T> withTraceCount(matches: (String) -> Boolean, block: (TraceCount) -> T): T {
    val count = TraceCount()
    val tracer = object : CompositionTracer {
        override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {
            if (matches(info)) count.increment()
        }

        override fun traceEventEnd() = Unit

        override fun isTraceInProgress(): Boolean = true
    }
    Composer.setTracer(tracer = tracer)
    try {
        return block(count)
    } finally {
        Composer.setTracer(tracer = null)
    }
}
