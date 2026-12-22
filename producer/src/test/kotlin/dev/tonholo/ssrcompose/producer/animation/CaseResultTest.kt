package dev.tonholo.ssrcompose.producer.animation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private val LENGTH = 1.seconds
private val JUST_UNDER_LENGTH = LENGTH - 1.milliseconds
private val NO_WAIT = Latencies(median = Duration.ZERO, high = Duration.ZERO, max = Duration.ZERO, count = 1)

class CaseResultTest {
    @Test
    fun `given one screen, when its frames and documents are judged, then only a waiting device may hold back both`() {
        // Arrange
        val text = AnimationCase(kind = AnimationKind.Text, screens = 1, ackDelay = Duration.ZERO)
        val waiting = text.copy(ackDelay = JUST_UNDER_LENGTH)
        val unchanged = text.copy(kind = AnimationKind.Unchanged)
        val results = mapOf(
            "text" to result(case = text, frames = 60, documents = 60),
            "text with no document" to result(case = text, frames = 60, documents = 0),
            "text with no frame" to result(case = text, frames = 0, documents = 1),
            "text between two documents" to result(case = waiting, frames = 0, documents = 0),
            "unchanged" to result(case = unchanged, frames = 60, documents = 0),
            "unchanged with a document" to result(case = unchanged, frames = 60, documents = 1),
            "unchanged with no frame" to result(case = unchanged, frames = 0, documents = 0),
        )

        // Act
        val plausible = results.filterValues { it.isPlausible }.keys

        // Assert
        assertEquals(expected = setOf("text", "text between two documents", "unchanged"), actual = plausible)
    }

    private fun result(case: AnimationCase, frames: Int, documents: Int) = CaseResult(
        case = case,
        length = LENGTH,
        frames = listOf(ScreenFrames(count = frames, longestGap = 16.milliseconds)),
        documents = documents,
        writes = NO_WAIT,
        firstScreens = NO_WAIT,
        busy = Duration.ZERO,
        collecting = Duration.ZERO,
    )
}
