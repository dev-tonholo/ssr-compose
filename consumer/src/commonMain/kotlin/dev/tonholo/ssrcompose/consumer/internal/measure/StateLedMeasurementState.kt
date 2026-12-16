package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateMapOf
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.handshake.DeviceContext

/** Shares state-led ownership and the current measurement generation with the rendering trees. */
internal class StateLedMeasurementState(private val currentDevice: () -> DeviceContext? = { null }) {
    private val owners = mutableStateMapOf<Int, Unit>()
    private val idsState = derivedStateOf { owners.keys.toSet() }
    val ids: Set<Int> get() = idsState.value

    val components = StateLedComponents(onChanged = ::ownershipChanged)

    private var counter = 0L
    private var device: DeviceContext? = null
    private var fonts: FontBundleVersion? = null

    fun generation(): Long {
        deviceChanged(next = currentDevice())
        return counter
    }

    fun deviceChanged(next: DeviceContext?) {
        if (next == device) return
        device = next
        counter++
    }

    fun fontsChanged(next: FontBundleVersion?) {
        if (next == fonts) return
        fonts = next
        counter++
    }

    private fun ownershipChanged(id: Int, stateLed: Boolean) {
        if (stateLed) owners[id] = Unit else owners.remove(key = id)
    }
}
