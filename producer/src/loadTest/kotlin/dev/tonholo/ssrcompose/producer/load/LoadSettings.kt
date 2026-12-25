package dev.tonholo.ssrcompose.producer.load

private const val DEFAULT_SESSIONS = 300
private const val DEFAULT_STAGE = 100
private const val DEFAULT_ARRIVAL_SECONDS = 10
private const val KEY_AND_VALUE = 2

/** What one run is asked to do, read from `key=value` arguments. */
internal data class LoadSettings(
    val sessions: Int = DEFAULT_SESSIONS,
    val stage: Int = DEFAULT_STAGE,
    val screen: LoadScreen = LoadScreen.Rows,
    val rate: Int? = null,
    val arrivals: Int? = null,
    val answer: UpdateAnswer? = null,
) {
    /** The sessions that arrive at [rate] after the stages: none without a rate. */
    val arrivalCount: Int
        get() = if (rate == null) 0 else arrivals ?: (rate * DEFAULT_ARRIVAL_SECONDS)

    companion object {
        /**
         * Reads `sessions`, `stage`, `screen`, `rate`, `arrivals` and `answer`.
         *
         * @throws IllegalArgumentException for another key, a value the key cannot take, or `answer` with the empty
         * screen, which never gets an update to answer.
         */
        fun parse(arguments: List<String>): LoadSettings {
            val settings = arguments.fold(initial = LoadSettings()) { settings, argument ->
                settings.with(argument = argument)
            }
            require(value = settings.answer == null || settings.screen != LoadScreen.Empty) {
                "'answer' needs a screen that changes, not '${LoadScreen.Empty.label}'"
            }
            return settings
        }

        private fun LoadSettings.with(argument: String): LoadSettings {
            val parts = argument.split('=', limit = KEY_AND_VALUE)
            require(value = parts.size == KEY_AND_VALUE) { "'$argument' is not key=value" }
            [val key, val value] = parts
            return when (key) {
                "sessions" -> copy(sessions = count(argument = argument, value = value))
                "stage" -> copy(stage = count(argument = argument, value = value))
                "screen" -> copy(screen = screen(argument = argument, label = value))
                "rate" -> copy(rate = count(argument = argument, value = value))
                "arrivals" -> copy(arrivals = count(argument = argument, value = value))
                "answer" -> copy(answer = answer(argument = argument, label = value))
                else -> throw IllegalArgumentException("Unknown argument '$key'")
            }
        }

        private fun count(argument: String, value: String): Int =
            requireNotNull(value.toIntOrNull()?.takeIf { it > 0 }) { "'$argument' needs a number above 0" }

        private fun screen(argument: String, label: String): LoadScreen {
            val screen = LoadScreen.entries.firstOrNull { it.label == label }
            return requireNotNull(screen) { "'$argument' names no screen of the load test" }
        }

        private fun answer(argument: String, label: String): UpdateAnswer {
            val answer = UpdateAnswer.entries.firstOrNull { it.label == label }
            return requireNotNull(answer) { "'$argument' must be shown, waiting or declined" }
        }
    }
}
