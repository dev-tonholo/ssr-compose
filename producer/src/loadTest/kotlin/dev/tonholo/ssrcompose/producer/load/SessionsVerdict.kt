package dev.tonholo.ssrcompose.producer.load

private const val SC_011_SESSIONS = 10_000
private const val SCOPE = "for one catalog version; the ten versions come with T103"

/** What a run without problems says about SC-011, 10,000 open screens on one server. */
internal fun sessionsVerdict(asked: Int, held: Int, swapped: Boolean): String = when {
    asked < SC_011_SESSIONS -> "SC-011 not checked: the run asked for fewer than $SC_011_SESSIONS sessions"
    held >= SC_011_SESSIONS && !swapped -> "SC-011 met $SCOPE"
    else -> "SC-011 not met on this run $SCOPE"
}
