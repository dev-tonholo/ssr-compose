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
    /** Returns whether each app identity field is within its supported length. */
    public fun isWithinBounds(): Boolean =
        version.length <= MAX_APP_FIELD_LENGTH &&
            variant.length <= MAX_APP_FIELD_LENGTH &&
            flavor.length <= MAX_APP_FIELD_LENGTH
}
