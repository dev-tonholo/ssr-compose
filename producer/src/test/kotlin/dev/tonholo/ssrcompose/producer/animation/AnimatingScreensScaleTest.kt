package dev.tonholo.ssrcompose.producer.animation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Tag

private const val SCALE_TAG = "scale"

/**
 * Measures what animating screens do to a screen that is written and to sessions that open. It prints one row per
 * case and run. A bad number does not fail it.
 */
@Tag(SCALE_TAG)
class AnimatingScreensScaleTest {
    @Test
    fun `given animating screens, when another is written and sessions open, then every case completes`() {
        // Arrange
        val scenario = AnimationScenario()
        val warmup = scenario.copy(length = scenario.warmup)
        println("ANIMATION $scenario, cpus ${Runtime.getRuntime().availableProcessors()}")

        // Act
        val results = runBlocking(context = Dispatchers.Default) {
            warmup.cases().filter { it.screens == warmup.counts.max() }.forEach { case ->
                CaseRun(scenario = warmup, case = case).measure()
            }
            println(TABLE_HEADER)
            (1..scenario.runs).flatMap { run ->
                scenario.cases().map { case ->
                    CaseRun(scenario = scenario, case = case).measure().also { println(it.row(run = run)) }
                }
            }
        }

        // Assert
        assertEquals(expected = scenario.cases().size * scenario.runs, actual = results.size)
    }
}
