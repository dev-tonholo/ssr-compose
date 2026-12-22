package dev.tonholo.ssrcompose.producer.load

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val TOUCHED_HEAP_KB = 1_048_576L
private const val EXACT_BUDGET_KB = 22_076_424L
private const val BUDGET_OVER_AN_EXACT_FIT_KB = 22_077_647L
private const val SESSIONS_THAT_FIT = 9_997L
private const val FIXED_NATIVE_KB = 200_000L
private const val NATIVE_KB_PER_SESSION = 1_000L
private const val BUDGET_UNDER_ONE_SESSION_KB = 320_000L

class ProjectionBudgetTest {
    @Test
    fun `given many sessions, when projected, then their heap in whole MiB and native memory fit`() {
        // Arrange
        val stages = stagesOfEvenSessions()

        // Act
        val projection = assertNotNull(stages.projectionIn(budgetKb = BUDGET_OVER_AN_EXACT_FIT_KB))

        // Assert
        val runKb = projection.heapMb * 1_024 + FIXED_NATIVE_KB + projection.heapSessions * NATIVE_KB_PER_SESSION
        assertTrue(actual = runKb <= BUDGET_OVER_AN_EXACT_FIT_KB, message = "The run takes $runKb KB")
        assertEquals(expected = SESSIONS_THAT_FIT, actual = projection.sessionsFit)
    }

    @Test
    fun `given a budget that holds a run exactly, when projected, then all its sessions fit`() {
        // Arrange
        val stages = stagesOfEvenSessions()

        // Act
        val projection = stages.projectionIn(budgetKb = EXACT_BUDGET_KB)

        // Assert
        val expected = Projection(sessionsFit = SESSIONS_THAT_FIT, heapSessions = SESSIONS_THAT_FIT, heapMb = 11_601)
        assertEquals(expected = expected, actual = projection)
    }

    @Test
    fun `given a budget short of one session in whole MiB, when projected, then none fits`() {
        // Arrange
        val stages = stagesOfEvenSessions()

        // Act
        val projection = stages.projectionIn(budgetKb = BUDGET_UNDER_ONE_SESSION_KB)

        // Assert
        assertEquals(expected = Projection(sessionsFit = 0, heapSessions = 0, heapMb = 115), actual = projection)
    }

    private fun stagesOfEvenSessions(): MemoryStages {
        val stages = stagesReading(
            evenMemory(sessions = 0),
            evenMemory(sessions = 100),
            evenMemory(sessions = 200),
        )
        stages.readBase()
        stages.readStage(sessions = 100)
        stages.readStage(sessions = 200)
        return stages
    }

    private fun evenMemory(sessions: Long) = memory(
        heapUsedKb = 100_000 + sessions * 1_000,
        residentKb = TOUCHED_HEAP_KB + FIXED_NATIVE_KB + sessions * NATIVE_KB_PER_SESSION,
        heapCommittedKb = TOUCHED_HEAP_KB,
    )

    private fun MemoryStages.projectionIn(budgetKb: Long): Projection? {
        val heldAtTheBaseKb = TOUCHED_HEAP_KB + FIXED_NATIVE_KB
        return projection(hostAvailableKb = budgetKb - heldAtTheBaseKb, reserveKb = 0)
    }
}
