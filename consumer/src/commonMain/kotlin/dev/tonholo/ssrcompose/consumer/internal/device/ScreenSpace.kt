package dev.tonholo.ssrcompose.consumer.internal.device

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.tonholo.ssrcompose.core.document.MAX_MEASUREMENT_DP
import dev.tonholo.ssrcompose.core.document.Viewport

/** The space the app gives a screen, in dp. [current] is snapshot state and is null until there is a usable space. */
internal interface ScreenSpace {
    val current: Viewport?

    /** Snapshot state: the room the app gives the screen now, or null when there is none. */
    val room: Viewport? get() = current

    /** Snapshot state: true once a real loading layout has answered the last [expectLoadingMeasure]. */
    val loadingMeasured: Boolean get() = true

    fun expectLoadingMeasure() = Unit
}

/**
 * The [ScreenSpace] that keeps the last usable space a real loading layout recorded. A space with an empty side is
 * not usable, and a side above the protocol's limit is capped to it. A problem or a document records nothing, since
 * its room says nothing about the room the screen has while loading. A loading layout always answers an
 * [expectLoadingMeasure], and an empty space leaves the last usable one as it was.
 */
internal class MeasuredScreenSpace : ScreenSpace {
    override var current: Viewport? by mutableStateOf(value = null)
        private set
    private var requested by mutableIntStateOf(value = 0)
    private var answered by mutableIntStateOf(value = 0)

    override val loadingMeasured: Boolean get() = answered >= requested

    override fun expectLoadingMeasure() {
        requested += 1
    }

    /** Reads [requested] on purpose: the layout that calls this measures again when a new request comes. */
    fun record(width: Float, height: Float, content: ShownContent) {
        val request = requested
        if (content != ShownContent.Loading) return
        if (width > 0f && height > 0f) {
            current = Viewport(
                width = width.coerceAtMost(maximumValue = MAX_MEASUREMENT_DP),
                height = height.coerceAtMost(maximumValue = MAX_MEASUREMENT_DP),
            )
        }
        answered = request
    }
}
