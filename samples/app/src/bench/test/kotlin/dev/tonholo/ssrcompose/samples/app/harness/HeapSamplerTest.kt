package dev.tonholo.ssrcompose.samples.app.harness

import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

private val SAMPLE_INTERVAL = 100.milliseconds
private val PHASE_LENGTH = 250.milliseconds
private val WAIT_FOR_RESULT = 200.milliseconds
private const val SLOW_SAMPLE_KILOBYTES = 5L

class HeapSamplerTest {
    @Test
    fun `given heap readings that rise and fall, when a phase runs, then the peak is the highest reading`() = runTest {
        // Arrange
        val readings = listOf(10L, 30L, 20L).iterator()

        // Act
        val peak = peakHeapKilobytes(
            interval = SAMPLE_INTERVAL,
            dispatcher = StandardTestDispatcher(scheduler = testScheduler),
            read = { if (readings.hasNext()) readings.next() else 0L },
        ) { delay(PHASE_LENGTH) }

        // Assert
        assertEquals(expected = 30L, actual = peak)
    }

    @Test
    fun `given a sample still being read, when the phase ends, then the peak waits for that sample`() = runTest {
        // Arrange
        val sampleStarted = CountDownLatch(1)
        val releaseSample = CountDownLatch(1)
        val sampleFinished = AtomicBoolean(false)
        val slowRead = {
            sampleStarted.countDown()
            releaseSample.await()
            sampleFinished.set(true)
            SLOW_SAMPLE_KILOBYTES
        }

        // Act
        val peak = async(Dispatchers.Default) {
            peakHeapKilobytes(interval = SAMPLE_INTERVAL, read = slowRead) { sampleStarted.await() }
        }
        withContext(Dispatchers.Default) { delay(WAIT_FOR_RESULT) }
        val finishedEarly = peak.isCompleted
        releaseSample.countDown()

        // Assert
        assertFalse(actual = finishedEarly)
        assertEquals(expected = SLOW_SAMPLE_KILOBYTES, actual = peak.await())
    }
}
