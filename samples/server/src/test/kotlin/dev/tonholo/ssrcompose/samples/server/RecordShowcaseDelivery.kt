package dev.tonholo.ssrcompose.samples.server

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest

/** Writes the recording again. Only the `recordShowcaseDelivery` Gradle task runs it. */
class RecordShowcaseDelivery {
    @Test
    fun `given the sample producer, when the delivery is played, then the recording file reads back as those frames`() =
        runTest {
            // Arrange
            val played = playDelivery(tickSteps = DeliveryTickSteps)

            // Act
            ShowcaseRecording.write(frames = played.frames)
            val readBack = ShowcaseRecording.read()

            // Assert
            assertEquals(
                expected = played.frames.map { it.cause to it.bytes.decodeToString() },
                actual = readBack.map { it.cause to it.bytes.decodeToString() },
            )
        }
}
