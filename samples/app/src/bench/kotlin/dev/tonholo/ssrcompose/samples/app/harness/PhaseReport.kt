package dev.tonholo.ssrcompose.samples.app.harness

private const val PHASE_KEY = "phase"
private const val PAIR_SEPARATOR = " "
private const val KEY_VALUE_SEPARATOR = "="

/** The numbers of one phase of a run, written as one line of `key=value` pairs for the script to read. */
internal data class PhaseReport(val phase: String, val numbers: Map<String, String>) {
    fun toLine(): String =
        (listOf(PHASE_KEY to phase) + numbers.toList()).joinToString(separator = PAIR_SEPARATOR) { (key, value) ->
            "$key$KEY_VALUE_SEPARATOR$value"
        }

    companion object {
        fun parse(line: String): PhaseReport {
            val pairs = line.split(PAIR_SEPARATOR).associate { pair ->
                pair.substringBefore(KEY_VALUE_SEPARATOR) to pair.substringAfter(KEY_VALUE_SEPARATOR)
            }
            val phase = checkNotNull(pairs[PHASE_KEY]) { "Line has no $PHASE_KEY: $line" }
            return PhaseReport(phase = phase, numbers = pairs - PHASE_KEY)
        }
    }
}
