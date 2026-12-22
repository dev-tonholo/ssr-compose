package dev.tonholo.ssrcompose.consumer.internal.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.tonholo.ssrcompose.consumer.internal.device.ScreenSpace
import dev.tonholo.ssrcompose.core.document.Viewport

internal class FakeScreenSpace(initial: Viewport?) : ScreenSpace {
    override var current: Viewport? by mutableStateOf(initial)
    override var loadingMeasured: Boolean by mutableStateOf(true)
    override var room: Viewport? by mutableStateOf(value = initial)
    var measuresAtOnce = true

    override fun expectLoadingMeasure() {
        loadingMeasured = measuresAtOnce
    }
}
