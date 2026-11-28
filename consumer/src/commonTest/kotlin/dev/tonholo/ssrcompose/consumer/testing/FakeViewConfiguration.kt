package dev.tonholo.ssrcompose.consumer.testing

import androidx.compose.ui.platform.ViewConfiguration

private const val UNUSED_TIMEOUT_MILLIS = 1L
private const val UNUSED_TOUCH_SLOP = 1f

object FakeViewConfiguration : ViewConfiguration {
    override val longPressTimeoutMillis: Long = UNUSED_TIMEOUT_MILLIS
    override val doubleTapTimeoutMillis: Long = UNUSED_TIMEOUT_MILLIS
    override val doubleTapMinTimeMillis: Long = UNUSED_TIMEOUT_MILLIS
    override val touchSlop: Float = UNUSED_TOUCH_SLOP
}
