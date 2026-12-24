@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.consumer.ScreenProblem
import dev.tonholo.ssrcompose.core.document.DocumentPatch
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val SHOWN_REVISION = 1L
private const val PATCH_REVISION = 2L

class ConsumerSessionPatchTest {
    @Test
    fun `given a shown screen, when a ScreenPatch arrives, then the answer is unreadable`() = runTest {
        // Arrange
        val harness = showingDocument(revision = SHOWN_REVISION)
        val patch = ProducerMessage.ScreenPatch(
            revision = PATCH_REVISION,
            base = SHOWN_REVISION,
            pending = false,
            content = DocumentPatch(),
        )

        // Act
        harness.connection.deliver(message = patch)
        runCurrent()

        // Assert
        assertEquals(expected = ScreenProblem.AnswerUnreadable, actual = harness.problem())
        assertTrue(actual = harness.connection.closed)
    }
}
