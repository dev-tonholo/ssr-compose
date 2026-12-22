package dev.tonholo.ssrcompose.producer.animation

import kotlin.time.TimeSource.Monotonic.ValueTimeMark

/** When the documents of one client arrived. The coroutine that receives them writes it. Read it after that ended. */
internal class DocumentLog {
    private val arrivals = mutableListOf<ValueTimeMark>()

    fun arrived(at: ValueTimeMark) {
        arrivals += at
    }

    fun countBetween(start: ValueTimeMark, end: ValueTimeMark): Int = arrivals.count { it in start..end }
}
