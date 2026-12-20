@file:OptIn(InternalSsrComposeApi::class)

package dev.tonholo.ssrcompose.samples.server

import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest

private const val FRAME_BREAK = "\n--\n"

private fun RecordedFrame.contract() = "${cause}\n${message.contract()}"

class DeliveryContractTest {
    @Test
    fun `given the recorded delivery session, when the sample producer plays it again, then every frame keeps what the app bindings read`() =
        runTest {
            // Arrange
            val recorded = ShowcaseRecording.read().map { it.contract() }

            // Act
            val played = playDelivery(tickSteps = DeliveryTickSteps).frames.map { it.contract() }

            // Assert
            assertEquals(
                expected = recorded.joinToString(separator = FRAME_BREAK),
                actual = played.joinToString(separator = FRAME_BREAK),
            )
        }
}
