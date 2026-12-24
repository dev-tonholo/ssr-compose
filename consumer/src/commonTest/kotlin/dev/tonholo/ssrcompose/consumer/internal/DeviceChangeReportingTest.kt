@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal

import dev.tonholo.ssrcompose.consumer.internal.session.DEVICE
import dev.tonholo.ssrcompose.consumer.internal.session.Harness
import dev.tonholo.ssrcompose.consumer.internal.session.acceptedHarness
import dev.tonholo.ssrcompose.core.handshake.Theme
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private val LANDSCAPE = DEVICE.copy(screenWidthPx = 2400, screenHeightPx = 1080)
private val LIGHT = DEVICE.copy(theme = Theme.Light)

class DeviceChangeReportingTest {
    @Test
    fun `given a change before the answer, when the app is accepted, then the latest device is sent once`() = runTest {
        // Arrange
        val harness = Harness(scope = this)
        harness.start()
        runCurrent()
        harness.changeDevice(device = LANDSCAPE)
        harness.changeDevice(device = LIGHT)

        // Act
        harness.accept()

        // Assert
        assertEquals(expected = listOf(ConsumerMessage.DeviceChanged(device = LIGHT)), actual = harness.changesSent())
    }

    @Test
    fun `given an accepted app, when the same device is read again, then nothing is sent`() = runTest {
        // Arrange
        val harness = acceptedHarness()

        // Act
        harness.changeDevice(device = DEVICE.copy())

        // Assert
        assertEquals(expected = emptyList(), actual = harness.changesSent())
    }

    @Test
    fun `given an accepted app, when two values change in turn, then each is sent in order`() = runTest {
        // Arrange
        val harness = acceptedHarness()

        // Act
        harness.changeDevice(device = LANDSCAPE)
        harness.changeDevice(device = LIGHT)

        // Assert
        val expected = listOf(
            ConsumerMessage.DeviceChanged(device = LANDSCAPE),
            ConsumerMessage.DeviceChanged(device = LIGHT),
        )
        assertEquals(expected = expected, actual = harness.changesSent())
    }

    @Test
    fun `given a change that was sent, when the introduced values return, then they are sent too`() = runTest {
        // Arrange
        val harness = acceptedHarness()
        harness.changeDevice(device = LANDSCAPE)

        // Act
        harness.changeDevice(device = DEVICE)

        // Assert
        val expected = listOf(
            ConsumerMessage.DeviceChanged(device = LANDSCAPE),
            ConsumerMessage.DeviceChanged(device = DEVICE),
        )
        assertEquals(expected = expected, actual = harness.changesSent())
    }
}

private fun Harness.changesSent(): List<ConsumerMessage.DeviceChanged> =
    connection.messagesAfterIntroduction().filterIsInstance<ConsumerMessage.DeviceChanged>()
