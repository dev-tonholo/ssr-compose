package dev.tonholo.ssrcompose.producer.load

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private val firstScreenLimit = 1.seconds

/**
 * What a 99th percentile says about SC-005, a first screen in under one second. The time is only the server's share,
 * so it can rule the criterion out and never show that it holds.
 */
internal fun firstScreenVerdict(percentile99: Duration): String =
    if (percentile99 >= firstScreenLimit) "SC-005 cannot hold at this rate" else "SC-005 not ruled out"
