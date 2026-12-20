@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class ConsumerSessionLateSpaceTest {
    @Test
    fun `given a space that arrives late, when the app is accepted, then the screen opens in it`() = runTest {
        // Arrange
        val harness = Harness(scope = this, space = null)
        harness.start()
        runCurrent()
        val sentBeforeSpace = harness.connection.sent.size

        // Act
        harness.changeSpace(space = LATE_SPACE)
        harness.accept()

        // Assert
        assertEquals(expected = 0, actual = sentBeforeSpace)
        assertEquals(
            expected = listOf<ConsumerMessage>(ConsumerMessage.OpenScreen(screen = SCREEN, viewport = LATE_SPACE)),
            actual = harness.connection.messagesAfterIntroduction(),
        )
    }
}
