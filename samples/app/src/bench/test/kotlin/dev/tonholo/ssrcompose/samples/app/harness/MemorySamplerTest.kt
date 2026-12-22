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
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

private val SAMPLE_INTERVAL = 100.milliseconds
private val PHASE_LENGTH = 250.milliseconds
private val WAIT_FOR_RESULT = 200.milliseconds
private const val SLOW_SAMPLE_KILOBYTES = 5L

class MemorySamplerTest {
    @Test
    fun `given heap readings that rise and fall, when a phase runs, then the peak is the highest reading`() = runTest {
        // Arrange
        val readings = listOf(10L, 30L, 20L).iterator()

        // Act
        val peaks = peakMemory(
            interval = SAMPLE_INTERVAL,
            dispatcher = StandardTestDispatcher(scheduler = testScheduler),
            readers = MemoryReaders(
                resident = { 0L },
                heap = { if (readings.hasNext()) readings.next() else 0L },
                native = { 0L },
            ),
        ) { delay(PHASE_LENGTH) }

        // Assert
        assertEquals(expected = 30L, actual = peaks.heapKilobytes)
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
            val readers = MemoryReaders(resident = { 0L }, heap = slowRead, native = { 0L })
            peakMemory(interval = SAMPLE_INTERVAL, readers = readers) { sampleStarted.await() }
        }
        withContext(Dispatchers.Default) { delay(WAIT_FOR_RESULT) }
        val finishedEarly = peak.isCompleted
        releaseSample.countDown()

        // Assert
        assertFalse(actual = finishedEarly)
        assertEquals(expected = SLOW_SAMPLE_KILOBYTES, actual = peak.await().heapKilobytes)
    }

    @Test
    fun `given native readings that rise and fall, when a phase runs, then its peak is the highest reading`() =
        runTest {
            // Arrange
            val native = listOf(10L, 30L, 20L)

            // Act
            val peaks = peaks(heap = listOf(1L, 2L, 3L), native = native)

            // Assert
            assertEquals(expected = 3L, actual = peaks.heapKilobytes)
            assertEquals(expected = 30L, actual = peaks.nativeKilobytes)
        }

    @Test
    fun `given native memory highest at the end, when a phase ends, then the peak has that last reading`() =
        runTest {
            // Arrange
            val native = listOf(10L, 30L, 20L, 40L)

            // Act
            val peaks = peaks(heap = listOf(1L, 2L, 3L), native = native)

            // Assert
            assertEquals(expected = 40L, actual = peaks.nativeKilobytes)
        }

    @Test
    fun `given resident readings that rise and fall, when a phase runs, then its peak is the highest reading`() =
        runTest {
            // Arrange
            val resident = listOf(10L, 30L, 20L)

            // Act
            val peaks = peaks(resident = resident)

            // Assert
            assertEquals(expected = 30L, actual = peaks.residentKilobytes)
        }

    @Test
    fun `given resident memory highest at the end, when a phase ends, then the peak has that last reading`() =
        runTest {
            // Arrange
            val resident = listOf(10L, 30L, 20L, 40L)

            // Act
            val peaks = peaks(resident = resident)

            // Assert
            assertEquals(expected = 40L, actual = peaks.residentKilobytes)
        }

    private suspend fun TestScope.peaks(
        heap: List<Long> = listOf(0L, 0L, 0L),
        native: List<Long> = listOf(0L, 0L, 0L),
        resident: List<Long> = listOf(0L, 0L, 0L),
    ): MemoryPeaks {
        val residentReadings = resident.iterator()
        val heapReadings = heap.iterator()
        val nativeReadings = native.iterator()
        return peakMemory(
            interval = SAMPLE_INTERVAL,
            dispatcher = StandardTestDispatcher(scheduler = testScheduler),
            readers = MemoryReaders(
                resident = { if (residentReadings.hasNext()) residentReadings.next() else 0L },
                heap = { if (heapReadings.hasNext()) heapReadings.next() else 0L },
                native = { if (nativeReadings.hasNext()) nativeReadings.next() else 0L },
            ),
        ) { delay(PHASE_LENGTH) }
    }
}
