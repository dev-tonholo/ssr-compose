package dev.tonholo.ssrcompose.producer.animation

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private val INVALID_RUNS = listOf(0, -1)

class AnimationScenarioTest {
    @Test
    fun `given no run to measure, when a scenario is made, then the error names the property`() {
        for (runs in INVALID_RUNS) {
            // Act
            val error = assertFailsWith<IllegalArgumentException> { AnimationScenario(runs = runs) }

            // Assert
            assertContains(error.message.orEmpty(), "ssrcompose.animation.runs")
        }
    }

    @Test
    fun `given a warm up time or none, when its cases are asked for, then only the time gives cases`() {
        // Arrange
        val warm = AnimationScenario(counts = listOf(1, 4), warmup = 1.seconds)
        val cold = warm.copy(warmup = Duration.ZERO)

        // Act
        val screens = listOf(warm, cold).map { scenario -> scenario.warmupCases().map { it.screens }.distinct() }

        // Assert
        assertEquals(expected = listOf(listOf(4), emptyList()), actual = screens)
    }
}
