package dev.tonholo.ssrcompose.producer.internal.reason

import dev.tonholo.ssrcompose.core.handshake.RefusalKind

/**
 * User-facing English reason texts for session refusals and unavailable screens.
 */
internal object ReasonTexts {
    private const val CONTRACT_TOO_OLD =
        "This app is too old for the server. Please update the app."
    private const val CONTRACT_TOO_NEW =
        "This app is newer than the server. Please try again later."
    private const val VERSION_NOT_SUPPORTED =
        "This version of the app is no longer supported. Please update the app."
    private const val INTRODUCTION_NOT_VALID =
        "The server could not read this app's request. Please try again."
    private const val SCREEN_UNAVAILABLE =
        "This screen cannot be shown right now."

    /**
     * Returns the user-facing refusal reason for [kind].
     */
    fun refusal(kind: RefusalKind): String = when (kind) {
        RefusalKind.ContractVersionTooOld -> CONTRACT_TOO_OLD
        RefusalKind.ContractVersionTooNew -> CONTRACT_TOO_NEW
        RefusalKind.CatalogVersionNotSupported,
        RefusalKind.FontVersionNotSupported,
        -> VERSION_NOT_SUPPORTED
        RefusalKind.IntroductionNotValid -> INTRODUCTION_NOT_VALID
    }

    /**
     * Returns the user-facing reason when a screen cannot be shown.
     */
    fun screenUnavailable(): String = SCREEN_UNAVAILABLE
}
