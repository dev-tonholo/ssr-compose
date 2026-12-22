package dev.tonholo.ssrcompose.producer.load

import kotlin.time.Duration

private const val PERCENT = 100.0
private const val DISTURBING_PERCENT = 10.0

/**
 * What one phase of a run took. [sceneThread] and [process] are processor times, and are null where the JVM cannot
 * read them. [clients] is the part of [process] that the fake apps spent answering. [loadAverage] is the one at the
 * end of the phase, and is below 0 where it cannot be read.
 */
internal data class PhaseCost(
    val wall: Duration,
    val sceneThread: Duration?,
    val process: Duration?,
    val collection: Duration,
    val clients: Duration,
    val loadAverage: Double,
) {
    fun text(): String = "wall ${wall.millisecondsText()}, scene thread ${sceneThread.millisecondsText()}, " +
        "process ${process.millisecondsText()}, garbage collection ${collection.millisecondsText()}, " +
        "fake apps ${clientsText()}, load average ${loadAverage.takeIf { it >= 0 } ?: "unknown"}"

    private fun clientsText(): String {
        val whole = process?.takeIf { it > Duration.ZERO } ?: return "unknown"
        val percent = clients / whole * PERCENT
        val disturbed = if (percent > DISTURBING_PERCENT) ", the clients disturbed the times" else ""
        return "${percent.toInt()}% of the process$disturbed"
    }
}

internal fun Duration?.millisecondsText(): String = this?.let { "${it.inWholeMilliseconds} ms" } ?: "unknown"
