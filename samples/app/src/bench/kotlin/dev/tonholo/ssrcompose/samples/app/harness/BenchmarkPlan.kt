package dev.tonholo.ssrcompose.samples.app.harness

import android.content.Intent

private const val HOME_SCREEN = "home"
private const val DEFAULT_LABEL = "run"
private const val DEFAULT_STILL_SECONDS = 60
private const val DEFAULT_SCROLL_SECONDS = 30

/** Reads the extras a launch carries. */
internal interface IntentExtras {
    fun string(key: String): String?

    fun int(key: String, default: Int): Int

    fun boolean(key: String, default: Boolean): Boolean

    companion object {
        fun of(intent: Intent) = object : IntentExtras {
            override fun string(key: String) = intent.getStringExtra(key)

            override fun int(key: String, default: Int) = intent.getIntExtra(key, default)

            override fun boolean(key: String, default: Boolean) = intent.getBooleanExtra(key, default)
        }
    }
}

/** What one launch of the benchmark activity is asked to do. */
internal data class BenchmarkPlan(
    val screen: String,
    val label: String,
    val stillSeconds: Int,
    val scrollSeconds: Int,
    val memoryOnly: Boolean = false,
) {
    companion object {
        const val EXTRA_SCREEN = "screen"
        const val EXTRA_LABEL = "label"
        const val EXTRA_STILL_SECONDS = "stillSeconds"
        const val EXTRA_SCROLL_SECONDS = "scrollSeconds"
        const val EXTRA_MEMORY_ONLY = "memoryOnly"

        fun from(extras: IntentExtras) = BenchmarkPlan(
            screen = extras.string(key = EXTRA_SCREEN) ?: HOME_SCREEN,
            label = extras.string(key = EXTRA_LABEL) ?: DEFAULT_LABEL,
            stillSeconds = extras.int(key = EXTRA_STILL_SECONDS, default = DEFAULT_STILL_SECONDS),
            scrollSeconds = extras.int(key = EXTRA_SCROLL_SECONDS, default = DEFAULT_SCROLL_SECONDS),
            memoryOnly = extras.boolean(key = EXTRA_MEMORY_ONLY, default = false),
        )
    }
}
