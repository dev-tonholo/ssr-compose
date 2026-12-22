package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.producer.Producer
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

private const val HELD = 10
private const val UNHEARD = 3
private val roundLimit = 5.seconds

class StateWritePhaseTest {
    private val load = LoadProducer()
    private val problems = Problems()
    private val lines = mutableListOf<String>()

    @Test
    fun `given ten sessions that read one state, when written once, then the round ends when all have the value`() =
        runTest {
            holding(producer = load.producer) { held ->
                // Arrange
                val phase = phase()

                // Act
                val round = phase.writeOnce(held = held, number = 1)

                // Assert
                assertEquals(expected = HELD, actual = round.waits.size)
                assertEquals(expected = emptyList(), actual = round.missing)
            }
        }

    @Test
    fun `given a session that stops acknowledging, when written twice, then the second round says one is missing`() =
        runTest {
            val producer = FakeUnheardProducer(delegate = load.producer, unheard = UNHEARD)
            holding(producer = producer) { held ->
                // Arrange
                val phase = phase()
                producer.stopHearing()
                phase.writeOnce(held = held, number = 1)

                // Act
                val second = phase.writeOnce(held = held, number = 2)

                // Assert
                assertEquals(expected = listOf(UNHEARD), actual = second.missing)
                assertEquals(expected = HELD - 1, actual = second.waits.size)
                assertContains(charSequence = problems.first.orEmpty(), other = "1 of $HELD sessions")
                assertContains(charSequence = problems.first.orEmpty(), other = "session $UNHEARD")
            }
        }

    @Test
    fun `given a problem during the first write, when the writes run, then no other write follows`() = runTest {
        holding(producer = load.producer) { held ->
            // Arrange
            val phase = phase(
                countUp = {
                    load.countUp()
                    problems.report(problem = "a session ended early")
                },
            )

            // Act
            phase.run(held = held)

            // Assert
            assertEquals(expected = emptyList(), actual = lines.filter { "write 2" in it })
            assertContains(charSequence = lines.joinToString(), other = "write 1")
        }
    }

    @Test
    fun `given the empty screen, when the state write is due, then it is skipped and says why`() = runTest {
        holding(producer = load.producer) { held ->
            // Arrange
            val phase = phase(screen = LoadScreen.Empty)

            // Act
            phase.run(held = held)

            // Assert
            assertEquals(
                expected = listOf("LOAD state write skipped: the empty screen has no counter"),
                actual = lines,
            )
        }
    }

    private fun phase(screen: LoadScreen = LoadScreen.Rows, countUp: () -> Unit = load::countUp) = StateWritePhase(
        screen = screen,
        countUp = countUp,
        meter = PhaseMeter(clientWork = ClientWork(), loadAverage = { 0.0 }),
        report = LoadReport(print = { lines.add(element = it) }),
        problems = problems,
        limit = { roundLimit },
    )

    private suspend fun holding(producer: Producer, block: suspend CoroutineScope.(HeldSessions) -> Unit) {
        withContext(context = Dispatchers.Default) {
            supervisorScope {
                val held = HeldSessions(producer = producer, scope = this, problems = problems)
                held.openOneByOne(count = HELD, screen = LoadScreen.Rows, mayOpenAfter = { true })
                try {
                    block(held)
                } finally {
                    coroutineContext.cancelChildren()
                }
            }
        }
    }
}
