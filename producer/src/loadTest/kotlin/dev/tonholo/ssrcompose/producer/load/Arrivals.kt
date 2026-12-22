package dev.tonholo.ssrcompose.producer.load

import kotlin.time.Duration

/**
 * What sessions that arrived over time measured: how many were opened, the wait of each one from when it was due to
 * its first screen, and the most that waited at once.
 */
internal data class Arrivals(val opened: Int, val waits: List<Duration>, val mostWaiting: Int)
