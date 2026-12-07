package dev.tonholo.ssrcompose.producer.internal.session

import dev.tonholo.ssrcompose.producer.internal.ScreenFrame

/** An update from an open screen to its session. */
internal sealed interface ScreenEvent {
    /** A frame produced by the open screen. */
    data class Frame(val frame: ScreenFrame) : ScreenEvent
}
