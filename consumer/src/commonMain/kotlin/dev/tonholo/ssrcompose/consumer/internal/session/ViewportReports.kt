package dev.tonholo.ssrcompose.consumer.internal.session

import androidx.annotation.MainThread
import androidx.compose.runtime.snapshotFlow
import dev.tonholo.ssrcompose.consumer.internal.device.ScreenSpace
import dev.tonholo.ssrcompose.core.document.Viewport
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

private val ROOM_SETTLE_TIME = 100.milliseconds

/**
 * The room waiting to be told to the producer. A room starts to wait once it stayed the same for [ROOM_SETTLE_TIME],
 * and stops when it changes. It is due while it differs from the last viewport told. [onDue] is called when one may
 * have become due.
 */
@MainThread
internal class ViewportReports(private val onDue: () -> Unit) {
    private var told: Viewport? = null
    private var waiting: Viewport? = null
    private var isHeld = false

    val isDue: Boolean get() = !isHeld && waiting != null && waiting != told

    suspend fun follow(space: ScreenSpace) {
        snapshotFlow { space.room }.collectLatest { room ->
            waiting = null
            if (room == null) return@collectLatest
            delay(duration = ROOM_SETTLE_TIME)
            waiting = room
            onDue()
        }
    }

    /** Runs [send], which opens the screen with [viewport]. A room that settles meanwhile is due only afterwards. */
    suspend fun opening(viewport: Viewport, send: suspend () -> Unit) {
        told = viewport
        waiting = null
        isHeld = true
        send()
        isHeld = false
        onDue()
    }

    /** The message that leaves now. Ask [isDue] first. */
    fun take(): ConsumerMessage.ViewportChanged {
        val viewport = checkNotNull(value = waiting)
        told = viewport
        return ConsumerMessage.ViewportChanged(viewport = viewport)
    }
}
