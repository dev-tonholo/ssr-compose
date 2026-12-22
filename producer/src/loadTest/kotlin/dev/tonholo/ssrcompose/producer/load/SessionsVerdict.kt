package dev.tonholo.ssrcompose.producer.load

private const val SC_011_SESSIONS = 10_000
private const val SCOPE = "for one catalog version; the ten versions come with T103"

internal data class SessionsVerdict(val text: String, val failed: Boolean)

/** What a run without problems says about SC-011, 10,000 open screens on one server. */
internal fun sessionsVerdict(asked: Int, held: Int, swap: SwapUse, screen: LoadScreen): SessionsVerdict = when {
    screen != LoadScreen.Rows -> notChecked(
        reason = "the ${screen.label} screen has no text of its own session, so a mix-up would not be seen",
    )
    asked < SC_011_SESSIONS -> notChecked(reason = "the run asked for fewer than $SC_011_SESSIONS sessions")
    held >= SC_011_SESSIONS && swap == SwapUse.None -> SessionsVerdict(text = "SC-011 met $SCOPE", failed = false)
    else -> SessionsVerdict(
        text = "SC-011 not met on this run $SCOPE${swap.reason()}",
        failed = true,
    )
}

private fun SwapUse.reason(): String = when (this) {
    SwapUse.None -> ""
    SwapUse.Unknown -> "; its swap could not be read"
    SwapUse.Used -> "; the process had memory in swap"
}

private fun notChecked(reason: String) = SessionsVerdict(text = "SC-011 not checked: $reason", failed = false)
