package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.core.message.MessageCodec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.test.runTest

private const val NUMBER = 3

class LoadClientArrivalTest {
    private val listener = FakeClientListener()

    @Test
    fun `given a screen that is slow to decode, when the client gets it, then its arrival is before that`() = runTest {
        // Arrange
        val screen = MessageCodec.json().encode(message = emptyScreenMessage())
        val clock = FakeClock(scheduler = testScheduler)
        val client = LoadClient(
            number = NUMBER,
            screen = LoadScreen.Empty,
            listener = listener,
            codec = FakeSlowCodec(clock = clock, decoding = 1.seconds),
            timeSource = clock,
        )
        val sent = clock.markNow()

        // Act
        client.send(frame = screen)

        // Assert
        assertEquals(expected = Duration.ZERO, actual = listener.nextScreen().arrived - sent)
    }
}
