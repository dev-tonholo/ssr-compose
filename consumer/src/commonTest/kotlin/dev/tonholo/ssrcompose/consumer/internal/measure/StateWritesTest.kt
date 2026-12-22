package dev.tonholo.ssrcompose.consumer.internal.measure

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

private const val LIMIT = 2
private const val WRITTEN = 1
private const val THREADS = 8
private const val STATES_PER_THREAD = 200

class StateWritesTest {
    @Test
    fun `given a write in the block, when it ends, then the state is returned`() = runTest {
        // Arrange
        val state = mutableStateOf(value = 0)

        // Act
        val written = statesWrittenWhile(limit = LIMIT) { state.value = WRITTEN }

        // Assert
        assertEquals(expected = listOf<Any>(state), actual = written)
    }

    @Test
    fun `given a write by another coroutine while the block waits, when it ends, then the state is returned`() =
        runTest {
            // Arrange
            val state = mutableStateOf(value = 0)
            val waiting = CompletableDeferred<Unit>()
            val wrote = CompletableDeferred<Unit>()
            launch {
                waiting.await()
                state.value = WRITTEN
                wrote.complete(value = Unit)
            }

            // Act
            val written = statesWrittenWhile(limit = LIMIT) {
                waiting.complete(value = Unit)
                wrote.await()
            }

            // Assert
            assertEquals(expected = listOf<Any>(state), actual = written)
        }

    @Test
    fun `given a write inside a mutable snapshot, when the block ends, then the state is returned`() = runTest {
        // Arrange
        val state = mutableStateOf(value = 0)

        // Act
        val written = statesWrittenWhile(limit = LIMIT) {
            Snapshot.withMutableSnapshot { state.value = WRITTEN }
        }

        // Assert
        assertEquals(expected = listOf<Any>(state), actual = written)
    }

    @Test
    fun `given snapshots applied by several threads, when the block ends, then every state is returned`() = runTest {
        // Arrange
        val states = List(size = THREADS * STATES_PER_THREAD) { mutableStateOf(value = 0) }

        // Act
        val written = statesWrittenWhile(limit = states.size + 1) {
            withContext(context = Dispatchers.Default) {
                states.chunked(size = STATES_PER_THREAD).forEach { own ->
                    launch {
                        own.forEach { state -> Snapshot.withMutableSnapshot { state.value = WRITTEN } }
                    }
                }
            }
        }

        // Assert
        assertEquals(expected = states.size, actual = written.size)
        assertEquals(expected = states.toSet<Any>(), actual = written.toSet())
    }

    @Test
    fun `given a state a composition creates and writes, when it did not read it, then it is left out`() = runTest {
        // Arrange
        val read = mutableListOf<Any>()

        // Act
        val written = statesWrittenWhile(limit = LIMIT) {
            composing(isRead = { state -> state in read }) {
                Snapshot.withMutableSnapshot {
                    mutableStateOf(value = 0).value = WRITTEN
                    read += mutableStateOf(value = 0).apply { value = WRITTEN }
                }
            }
        }

        // Assert
        assertEquals(expected = read, actual = written)
    }

    @Test
    fun `given a state a composition creates and writes, when written again later, then it is returned`() = runTest {
        // Arrange
        val state = CompletableDeferred<MutableState<Int>>()

        // Act
        val written = statesWrittenWhile(limit = LIMIT) {
            composing(isRead = { false }) {
                Snapshot.withMutableSnapshot {
                    state.complete(value = mutableStateOf(value = 0).apply { value = WRITTEN })
                }
            }
            state.await().value = 0
        }

        // Assert
        assertEquals(expected = listOf<Any>(state.await()), actual = written)
    }

    @Test
    fun `given states from before a composition, when it writes them, then they are returned`() = runTest {
        // Arrange
        val composed = mutableStateOf(value = 0)
        val applied = mutableStateOf(value = 0)

        // Act
        val written = statesWrittenWhile(limit = LIMIT) {
            composing(isRead = { false }) {
                Snapshot.withMutableSnapshot { composed.value = WRITTEN }
                applied.value = WRITTEN
            }
        }

        // Assert
        assertEquals(expected = listOf<Any>(composed, applied), actual = written)
    }

    @Test
    fun `given another thread, when it writes during a composition, then the state is returned`() = runTest {
        // Arrange
        val foreign = mutableStateOf(value = 0)
        val other = CoroutineScope(context = Dispatchers.Default)

        // Act
        val written = statesWrittenWhile(limit = LIMIT) {
            composing(isRead = { false }) {
                val writing = other.launch { foreign.value = WRITTEN }
                while (!writing.isCompleted) Unit
            }
        }

        // Assert
        assertEquals(expected = listOf<Any>(foreign), actual = written)
    }

    @Test
    fun `given more states written than the limit, when the block ends, then only that many are kept`() = runTest {
        // Arrange
        val states = List(size = LIMIT + 1) { mutableStateOf(value = 0) }

        // Act
        val written = statesWrittenWhile(limit = LIMIT) { states.forEach { state -> state.value = WRITTEN } }

        // Assert
        assertEquals(expected = states.take(n = LIMIT), actual = written)
    }

    @Test
    fun `given one state written twice, when the block ends, then it is returned once`() = runTest {
        // Arrange
        val first = mutableStateOf(value = 0)
        val second = mutableStateOf(value = 0)

        // Act
        val written = statesWrittenWhile(limit = LIMIT) {
            first.value = WRITTEN
            first.value = 0
            second.value = WRITTEN
        }

        // Assert
        assertEquals(expected = listOf<Any>(first, second), actual = written)
    }
}
