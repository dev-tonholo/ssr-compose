package dev.tonholo.ssrcompose.consumer.internal.session

import kotlin.coroutines.CoroutineContext
import kotlin.time.TimeSource

/**
 * Where a screen's session encodes and decodes its messages, away from the main thread, and the clock that paces its
 * measurement reports.
 */
internal class SessionTiming(val decodingContext: CoroutineContext, val clock: TimeSource)
