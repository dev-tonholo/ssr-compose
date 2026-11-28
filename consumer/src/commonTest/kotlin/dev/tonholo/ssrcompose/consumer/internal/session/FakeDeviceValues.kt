package dev.tonholo.ssrcompose.consumer.internal.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.tonholo.ssrcompose.consumer.internal.device.DeviceValues
import dev.tonholo.ssrcompose.core.handshake.DeviceContext

internal class FakeDeviceValues(initial: DeviceContext) : DeviceValues {
    override var current: DeviceContext by mutableStateOf(initial)
}
