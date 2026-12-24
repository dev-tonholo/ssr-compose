package dev.tonholo.ssrcompose.core.message

import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi

private const val MAX_BUILT_BYTES = 8L * 1024 * 1024
private const val SCREEN_SHARE = 2

/** The bytes of the frames a document was built from: its whole `Screen`, and each `ScreenPatch` put on it since. */
@InternalSsrComposeApi
public data class BuiltBytes(val screen: Long, val patches: Long = 0) {
    public val total: Long get() = screen + patches

    /** Whether [total] is at most 8 MiB, or twice [screen] when that is more. */
    public val isWithinLimit: Boolean get() = total <= maxOf(a = MAX_BUILT_BYTES, b = SCREEN_SHARE * screen)

    public fun plusPatch(frameBytes: Int): BuiltBytes = copy(patches = patches + frameBytes)
}
