package dev.tonholo.ssrcompose.producer.load

private const val DEFAULT_SESSIONS = 300
private const val DEFAULT_STAGE = 100
private const val KEY_AND_VALUE = 2

/** What one run is asked to do, read from `key=value` arguments. */
internal data class LoadSettings(
    val sessions: Int = DEFAULT_SESSIONS,
    val stage: Int = DEFAULT_STAGE,
    val screen: LoadScreen = LoadScreen.Rows,
) {
    companion object {
        /**
         * Reads `sessions`, `stage` and `screen`.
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
                "screen" -> copy(screen = screen(argument = argument, label = value))
                else -> throw IllegalArgumentException("Unknown argument '$key'")
            }
        }

        private fun count(argument: String, value: String): Int =
            requireNotNull(value.toIntOrNull()?.takeIf { it > 0 }) { "'$argument' needs a number above 0" }

        private fun screen(argument: String, label: String): LoadScreen {
            val screen = LoadScreen.entries.firstOrNull { it.label == label }
            return requireNotNull(screen) { "'$argument' names no screen of the load test" }
        }
    }
}
