package dev.tonholo.ssrcompose.producer.load

import java.lang.management.ManagementFactory
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.newSingleThreadContext
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

private const val SCENE = "metered-scene"
private val work = 300.milliseconds
private val half = work / 2

@OptIn(DelicateCoroutinesApi::class, ExperimentalCoroutinesApi::class)
class PhaseMeterTest {
    private val meter = PhaseMeter(clientWork = ClientWork(), loadAverage = { 0.0 }, sceneThread = SCENE)

    @Test
    fun `given work on another thread, when a phase is metered, then the scene thread's time does not include it`() =
        runTest {
            newSingleThreadContext(name = SCENE).use { scene ->
                // Arrange
                withContext(context = scene) {}

                // Act
                val cost = costOfWork(on = Dispatchers.Default)

                // Assert
                val sceneThread = assertNotNull(cost.sceneThread)
                assertTrue(actual = sceneThread < half, message = "The scene thread took $sceneThread")
            }
        }

    @Test
    fun `given work on the scene thread, when a phase is metered, then its time includes that`() = runTest {
        newSingleThreadContext(name = SCENE).use { scene ->
            // Arrange
            withContext(context = scene) {}

            // Act
            val cost = costOfWork(on = scene)

            // Assert
            val sceneThread = assertNotNull(cost.sceneThread)
            assertTrue(actual = sceneThread >= work, message = "The scene thread took $sceneThread")
        }
    }

    @Test
    fun `given clients that took over a tenth of the process, when a phase is told, then it says they disturbed`() {
        // Arrange
        val cost = cost(process = 10.seconds, clients = 2.seconds)

        // Act
        val text = cost.text()

        // Assert
        assertContains(charSequence = text, other = "fake apps 20% of the process, the clients disturbed the times")
    }

    @Test
    fun `given a scene thread time that cannot be read, when a phase is told, then it says unknown`() {
        // Arrange
        val cost = cost(process = 10.seconds, clients = Duration.ZERO)

        // Act
        val text = cost.text()

        // Assert
        assertContains(charSequence = text, other = "scene thread unknown")
    }

    private suspend fun costOfWork(on: CoroutineDispatcher): PhaseCost =
        meter.metered { withContext(context = on) { burn(processorTime = work) } }.cost

    private fun burn(processorTime: Duration): Long {
        val threads = ManagementFactory.getThreadMXBean()
        val until = threads.currentThreadCpuTime + processorTime.inWholeNanoseconds
        return generateSequence { threads.currentThreadCpuTime }.first { it >= until }
    }

    private fun cost(process: Duration, clients: Duration) = PhaseCost(
        wall = process,
        sceneThread = null,
        process = process,
        collection = Duration.ZERO,
        clients = clients,
        loadAverage = 0.0,
    )
}
