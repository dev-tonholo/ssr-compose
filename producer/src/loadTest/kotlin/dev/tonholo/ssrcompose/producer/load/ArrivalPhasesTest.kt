package dev.tonholo.ssrcompose.producer.load

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

private const val RATE = 20
private const val STAGE_SIZE = 3
private const val SLOW_SESSION = 3
private const val HELD_BEFORE_THE_BURST = 5
private const val ROOM = 2

class ArrivalPhasesTest {
    private val lines = mutableListOf<String>()
    private val phases = ArrivalPhases(
        rate = RATE,
        screen = LoadScreen.Empty,
        meter = PhaseMeter(loadAverage = { 0.0 }),
        report = LoadReport(print = { lines.add(element = it) }),
        problems = Problems(),
    )

    @Test
    fun `given a fast median and a slow 99th percentile, when a stage ends, then SC-005 cannot hold`() = runTest {
        // Arrange
        val held = held(slow = mapOf(SLOW_SESSION to 2.seconds))

        // Act
        phases.openStage(held = held, number = 1, size = STAGE_SIZE, mayOpenAfter = { true })

        // Assert
        assertContains(charSequence = lines.first(), other = "SC-005 cannot hold at this rate")
        held.closeAll()
    }

    @Test
    fun `given a stage with room for all, when it ends, then its line says how many sessions it covers`() = runTest {
        // Arrange
        val held = held()

        // Act
        phases.openStage(held = held, number = 1, size = STAGE_SIZE, mayOpenAfter = { true })

        // Assert
        assertContains(charSequence = lines.first(), other = "$STAGE_SIZE of $STAGE_SIZE sessions")
        held.closeAll()
    }

    @Test
    fun `given a stage cut short, when it ends, then it gives no verdict on SC-005`() = runTest {
        // Arrange
        val held = held()

        // Act
        phases.openStage(held = held, number = 1, size = STAGE_SIZE, mayOpenAfter = { count -> count < ROOM })

        // Assert
        assertContains(charSequence = lines.first(), other = "$ROOM of $STAGE_SIZE sessions")
        assertContains(charSequence = lines.first(), other = "no verdict on SC-005")
        held.closeAll()
    }

    @Test
    fun `given held sessions, when new screens are timed, then as many are held as before`() = runTest {
        // Arrange
        val held = heldBeforeTheBurst()

        // Act
        phases.newScreens(held = held, mayOpenAfter = { true })

        // Assert
        assertEquals(expected = HELD_BEFORE_THE_BURST, actual = held.count)
        held.closeAll()
    }

    @Test
    fun `given no room for the whole burst, when it ends, then it says how many sessions are left`() = runTest {
        // Arrange
        val held = heldBeforeTheBurst()

        // Act
        phases.newScreens(held = held, mayOpenAfter = { count -> count < ROOM })

        // Assert
        assertContains(
            iterable = lines,
            element = "LOAD new screens: no room for 3 of $HELD_BEFORE_THE_BURST sessions; " +
                "the next lines cover $ROOM sessions",
        )
        held.closeAll()
    }

    private fun TestScope.held(slow: Map<Int, Duration> = emptyMap()): HeldSessions {
        val clock = FakeClock(scheduler = testScheduler)
        return HeldSessions(
            producer = FakeSlowProducer(clock = clock, pause = 10.milliseconds, slow = slow),
            scope = backgroundScope,
            problems = Problems(),
            timeSource = clock,
        )
    }

    private suspend fun TestScope.heldBeforeTheBurst(): HeldSessions = held().also {
        it.openOneByOne(count = HELD_BEFORE_THE_BURST, screen = LoadScreen.Empty, mayOpenAfter = { true })
    }
}
