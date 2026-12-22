package dev.tonholo.ssrcompose.producer.load

private const val SC_011_SESSIONS = 10_000
private const val SCOPE = "for one catalog version; the ten versions come with T103"

internal data class SessionsVerdict(val text: String, val failed: Boolean)

/** What a run without problems says about SC-011, 10,000 open screens on one server. */
internal fun sessionsVerdict(asked: Int, held: Int, swapped: Boolean, screen: LoadScreen): SessionsVerdict = when {
    screen != LoadScreen.Rows -> notChecked(
        reason = "the ${screen.label} screen has no text of its own session, so a mix-up would not be seen",
    )
    asked < SC_011_SESSIONS -> notChecked(reason = "the run asked for fewer than $SC_011_SESSIONS sessions")
    held >= SC_011_SESSIONS && !swapped -> SessionsVerdict(text = "SC-011 met $SCOPE", failed = false)
    else -> SessionsVerdict(text = "SC-011 not met on this run $SCOPE", failed = true)
}

private fun notChecked(reason: String) = SessionsVerdict(text = "SC-011 not checked: $reason", failed = false)
