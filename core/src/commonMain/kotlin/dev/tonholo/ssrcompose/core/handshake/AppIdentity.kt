package dev.tonholo.ssrcompose.core.handshake

import kotlinx.serialization.Serializable

private const val MAX_APP_FIELD_LENGTH = 64

/**
 * Fixed for a session. Self-declared and not proven.
 */
@Serializable
public data class AppIdentity(
    val version: String,
    val variant: String,
    val flavor: String = "",
) {
    /** Returns whether each app identity field is within its supported length and holds no control character. */
    public fun isWithinBounds(): Boolean =
        version.isSupportedAppField() && variant.isSupportedAppField() && flavor.isSupportedAppField()

    private fun String.isSupportedAppField(): Boolean =
        length <= MAX_APP_FIELD_LENGTH && none { character -> character.isISOControl() }
}
