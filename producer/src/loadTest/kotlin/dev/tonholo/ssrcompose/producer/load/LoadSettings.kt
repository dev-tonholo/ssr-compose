package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.producer.memory.DEFAULT_FLOOR_MB
import dev.tonholo.ssrcompose.producer.memory.DEFAULT_MARGIN_MB
import dev.tonholo.ssrcompose.producer.memory.DEFAULT_RESIDENT_LIMIT_MB
import dev.tonholo.ssrcompose.producer.memory.HostGuard
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private const val DEFAULT_SESSIONS = 300
private const val DEFAULT_STAGE = 100
private const val KEY_AND_VALUE = 2
private val DEFAULT_HOLD = 60.seconds

/** What one run is asked to do, read from `key=value` arguments. */
internal data class LoadSettings(
    val sessions: Int = DEFAULT_SESSIONS,
    val stage: Int = DEFAULT_STAGE,
    val screen: LoadScreen = LoadScreen.Rows,
    /** How many sessions arrive each second, or null to open them one by one and time nothing. */
    val rate: Int? = null,
    /** How long the sessions are held with nothing to do. */
    val hold: Duration = DEFAULT_HOLD,
    val guard: HostGuard = HostGuard(
        floorMb = DEFAULT_FLOOR_MB,
        marginMb = DEFAULT_MARGIN_MB,
        residentLimitMb = DEFAULT_RESIDENT_LIMIT_MB,
    ),
) {
    companion object {
        /**
         * Reads `sessions`, `stage`, `rate`, `hold` in seconds, `screen`, `floor`, `margin` and `resident`. The
         * last three are the limits of [HostGuard], in MB.
         *
         * @throws IllegalArgumentException for another key, or a value the key cannot take.
         */
        fun parse(arguments: List<String>): LoadSettings =
            arguments.fold(initial = LoadSettings()) { settings, argument -> settings.with(argument = argument) }

        private fun LoadSettings.with(argument: String): LoadSettings {
            val parts = argument.split('=', limit = KEY_AND_VALUE)
            require(value = parts.size == KEY_AND_VALUE) { "'$argument' is not key=value" }
            [val key, val value] = parts
            return when (key) {
                "sessions" -> copy(sessions = count(argument = argument, value = value))
                "stage" -> copy(stage = count(argument = argument, value = value))
                "rate" -> copy(rate = count(argument = argument, value = value))
                "hold" -> copy(hold = holdTime(argument = argument, value = value))
                "screen" -> copy(screen = screen(argument = argument, label = value))
                "floor" -> copy(guard = guard.copy(floorMb = megabytes(argument = argument, value = value)))
                "margin" -> copy(guard = guard.copy(marginMb = megabytes(argument = argument, value = value)))
                "resident" -> copy(guard = guard.copy(residentLimitMb = megabytes(argument = argument, value = value)))
                else -> throw IllegalArgumentException("Unknown argument '$key'")
            }
        }

        private fun count(argument: String, value: String): Int =
            requireNotNull(value.toIntOrNull()?.takeIf { it > 0 }) { "'$argument' needs a number above 0" }

        private fun holdTime(argument: String, value: String): Duration =
            requireNotNull(value.toIntOrNull()?.takeIf { it >= 0 }) { "'$argument' needs a number of seconds" }.seconds

        private fun megabytes(argument: String, value: String): Long =
            requireNotNull(value.toLongOrNull()?.takeIf { it >= 0 }) { "'$argument' needs a number of MB" }

        private fun screen(argument: String, label: String): LoadScreen {
            val screen = LoadScreen.entries.firstOrNull { it.label == label }
            return requireNotNull(screen) { "'$argument' names no screen of the load test" }
        }
    }
}
