package dev.tonholo.ssrcompose.producer.internal.session

import dev.tonholo.ssrcompose.producer.internal.ScreenFrame

/** An update from an open screen to its session. */
internal sealed interface ScreenEvent {
    /** A frame produced by the open screen. */
    data class Frame(val frame: ScreenFrame) : ScreenEvent

    /** The screen's frame flow stopped with [cause]. */
    data class Stopped(val cause: Throwable) : ScreenEvent
}
