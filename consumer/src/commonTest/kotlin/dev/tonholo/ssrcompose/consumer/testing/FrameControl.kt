@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.testing

import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.snapshots.Snapshot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestCoroutineScheduler

/** Steps a composition made by [composeWithFrames]: start what it launched, or run one frame. */
class FrameControl internal constructor(
    private val scheduler: TestCoroutineScheduler,
    private val clock: BroadcastFrameClock,
) {
    /** Applies pending state changes and starts the coroutines they launched, with no frame. */
    fun runEffects() {
        Snapshot.sendApplyNotifications()
        scheduler.runCurrent()
    }

    /** Applies pending state changes and recomposes, in one frame. */
    fun tick() {
        runEffects()
        clock.sendFrame(timeNanos = 0L)
        scheduler.runCurrent()
    }
}
