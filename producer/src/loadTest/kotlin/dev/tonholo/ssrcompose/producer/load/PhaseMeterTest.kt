package dev.tonholo.ssrcompose.producer.load

import java.lang.management.ManagementFactory
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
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
    private val sceneName = "$SCENE-${System.nanoTime()}"
    private val fakeApps = ClientWork()
    private val meter = PhaseMeter(clientWork = fakeApps, loadAverage = { 0.0 }, sceneThread = sceneName)

    @Test
    fun `given work on another thread, when a phase is metered, then the scene thread's time does not include it`() =
        runTest {
            onScene {
                // Arrange
                val elsewhere = Dispatchers.Default

                // Act
                val cost = costOfWork(on = elsewhere)

                // Assert
                val sceneThread = assertNotNull(cost.sceneThread)
                assertTrue(actual = sceneThread < half, message = "The scene thread took $sceneThread")
            }
        }

    @Test
    fun `given work on the scene thread, when a phase is metered, then its time includes that`() = runTest {
        onScene { scene ->
            // Arrange
            val metered = scene

            // Act
            val cost = costOfWork(on = metered)

            // Assert
            val sceneThread = assertNotNull(cost.sceneThread)
            assertTrue(actual = sceneThread >= work, message = "The scene thread took $sceneThread")
        }
    }

    @Test
    fun `given scene thread work before a phase, when the phase is metered, then it is not counted`() = runTest {
        onScene { scene ->
            // Arrange
            withContext(context = scene) { burn(processorTime = work) }

            // Act
            val cost = meter.metered {}.cost

            // Assert
            val sceneThread = assertNotNull(cost.sceneThread)
            assertTrue(actual = sceneThread < half, message = "The scene thread took $sceneThread")
        }
    }

    @Test
    fun `given processor time used before a phase, when the phase is metered, then it is not counted`() = runTest {
        // Arrange
        withContext(context = Dispatchers.Default) { burn(processorTime = work) }

        // Act
        val cost = meter.metered {}.cost

        // Assert
        val process = assertNotNull(cost.process)
        assertTrue(actual = process < half, message = "The process took $process")
    }

    @Test
    fun `given fake apps that answer in a phase, when the phase is metered, then their time is told`() = runTest {
        // Arrange
        val answering = work

        // Act
        val cost = meter.metered { fakeApps.add(amount = answering.inWholeNanoseconds) }.cost

        // Assert
        assertEquals(expected = answering, actual = cost.clients)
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

    private suspend fun onScene(block: suspend (CoroutineDispatcher) -> Unit) {
        val scene = newSingleThreadContext(name = sceneName)
        val thread = scene.use {
            val thread = withContext(context = it) { Thread.currentThread() }
            block(it)
            thread
        }
        thread.join()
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
