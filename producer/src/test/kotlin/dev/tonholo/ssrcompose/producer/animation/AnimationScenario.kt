package dev.tonholo.ssrcompose.producer.animation

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val PREFIX = "ssrcompose.animation."

/** What one animating screen changes while it asks for frames. */
internal enum class AnimationKind(val label: String) {
    Text(label = "text"),
    Unchanged(label = "unchanged"),
}

/** [screens] animating screens of one [kind], whose clients acknowledge [ackDelay] after a document. */
internal data class AnimationCase(val kind: AnimationKind, val screens: Int, val ackDelay: Duration)

/** The sizes of one measurement, each set by a system property. */
internal data class AnimationScenario(
    val counts: List<Int> = numbers(name = "counts", default = "0,1,2,4,8,16,32,64"),
    val ackDelays: List<Duration> = numbers(name = "ackMillis", default = "0,10,50").map { it.milliseconds },
    val rows: Int = number(name = "rows", default = 50),
    val warmup: Duration = number(name = "warmupSeconds", default = 3).seconds,
    val length: Duration = number(name = "seconds", default = 20).seconds,
    val runs: Int = number(name = "runs", default = 2),
) {
    init {
        require(value = runs > 0) { "${PREFIX}runs must be 1 or more, was $runs" }
    }

    /** Every case of one run. Screens that send nothing have nothing to acknowledge, so they get one delay. */
    fun cases(): List<AnimationCase> = counts.flatMap { screens ->
        ackDelays.map { delay -> AnimationCase(kind = AnimationKind.Text, screens = screens, ackDelay = delay) } +
            listOfNotNull(
                AnimationCase(kind = AnimationKind.Unchanged, screens = screens, ackDelay = ackDelays.first())
                    .takeIf { screens > 0 },
            )
    }

    /** The cases to run once before anything is measured: those with the most screens, or none with no [warmup]. */
    fun warmupCases(): List<AnimationCase> =
        if (warmup == Duration.ZERO) emptyList() else cases().filter { it.screens == counts.max() }
}

private fun number(name: String, default: Int): Int = System.getProperty(PREFIX + name)?.toInt() ?: default

private fun numbers(name: String, default: String): List<Int> =
    (System.getProperty(PREFIX + name) ?: default).split(",").map { it.trim().toInt() }
