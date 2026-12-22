package dev.tonholo.ssrcompose.producer.load

import kotlin.time.ComparableTimeMark
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestCoroutineScheduler

/** The virtual time of [scheduler], plus the time that a fake held the thread, which virtual time cannot show. */
internal class FakeClock(private val scheduler: TestCoroutineScheduler) : TimeSource.WithComparableMarks {
    var held: Duration = Duration.ZERO

    override fun markNow(): ComparableTimeMark = Mark(at = now())

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun now(): Duration = scheduler.currentTime.milliseconds + held

    private inner class Mark(private val at: Duration) : ComparableTimeMark {
        override fun elapsedNow(): Duration = now() - at

        override fun plus(duration: Duration): ComparableTimeMark = Mark(at = at + duration)

        override fun minus(other: ComparableTimeMark): Duration = at - (other as Mark).at

        override fun equals(other: Any?): Boolean = other is Mark && other.at == at

        override fun hashCode(): Int = at.hashCode()
    }
}
