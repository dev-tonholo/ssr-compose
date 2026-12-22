package dev.tonholo.ssrcompose.producer.load

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.test.runTest

private const val HELD = 3

class HoldPhaseTest {
    private val lines = mutableListOf<String>()
    private val problems = Problems()
    private val phase = HoldPhase(
        clientWork = ClientWork(),
        meter = PhaseMeter(loadAverage = { 0.0 }),
        report = LoadReport(print = { lines.add(element = it) }),
        problems = problems,
    )

    @Test
    fun `given a run that has a problem, when the hold is due, then nothing is held`() = runTest {
        // Arrange
        problems.report(problem = "a session ended early")

        // Act
        phase.hold(held = HELD, duration = 1.seconds)

        // Assert
        assertEquals(expected = emptyList(), actual = lines)
    }

    @Test
    fun `given a hold of no time, when the hold is due, then it says nothing was watched`() = runTest {
        // Arrange
        val none = Duration.ZERO

        // Act
        phase.hold(held = HELD, duration = none)

        // Assert
        assertEquals(expected = listOf("LOAD hold: skipped, nothing was watched"), actual = lines)
    }
}
