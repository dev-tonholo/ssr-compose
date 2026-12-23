package dev.tonholo.ssrcompose.producer.memory

import androidx.compose.runtime.mutableStateOf
import dev.tonholo.ssrcompose.producer.testing.ShownText
import kotlinx.coroutines.delay

private const val SETTLE_PAUSE_MS = 3000L

/**
 * Opens one more live session, changes a state only that session reads, and returns how many frames [sessions] render
 * because of the change.
 */
internal suspend fun framesForAnotherChange(sessions: MemorySessions): Long {
    val onlyReadThere = mutableStateOf(value = "before")
    return liveSessions { ShownText(text = onlyReadThere.value) }.whileOpen(count = 1) {
        delay(timeMillis = SETTLE_PAUSE_MS)
        val before = checkNotNull(sessions.framesRendered)
        onlyReadThere.value = "after"
        delay(timeMillis = SETTLE_PAUSE_MS)
        checkNotNull(sessions.framesRendered) - before
    }
}
