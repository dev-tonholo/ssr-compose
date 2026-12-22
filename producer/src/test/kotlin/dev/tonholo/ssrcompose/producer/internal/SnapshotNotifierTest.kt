package dev.tonholo.ssrcompose.producer.internal

import dev.tonholo.ssrcompose.producer.testing.FakeConcurrentObserverRegistry
import dev.tonholo.ssrcompose.producer.testing.FakeObserverRegistry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

@OptIn(ExperimentalCoroutinesApi::class)
class SnapshotNotifierTest {
    @Test
    fun `given several screens waiting, when they all join, then one write observer is registered`() = runTest {
        // Arrange
        val registry = FakeObserverRegistry<(Any) -> Unit>()
        val notifier = notifierWith(registry)

        // Act
        val screens = List(SCREEN_COUNT) { waitingScreen(notifier) }

        // Assert
        assertEquals(expected = ONE_OBSERVER, actual = registry.registered)
        screens.forEach { it.cancelAndJoin() }
    }

    @Test
    fun `given several screens waiting, when they leave one by one, then the observer goes with the last`() =
        runTest {
            // Arrange
            val registry = FakeObserverRegistry<(Any) -> Unit>()
            val notifier = notifierWith(registry)
            val screens = List(SCREEN_COUNT) { waitingScreen(notifier) }

            // Act
            val disposedWhileOneRemains = screens.dropLast(n = 1).map { screen ->
                screen.cancelAndJoin()
                registry.disposed
            }
            screens.last().cancelAndJoin()

            // Assert
            assertEquals(expected = List(SCREEN_COUNT - 1) { NO_OBSERVER }, actual = disposedWhileOneRemains)
            assertEquals(expected = ONE_OBSERVER, actual = registry.disposed)
        }

    @Test
    fun `given every screen has left, when a screen joins again, then a write observer is registered again`() =
        runTest {
            // Arrange
            val registry = FakeObserverRegistry<(Any) -> Unit>()
            val notifier = notifierWith(registry)
            waitingScreen(notifier).cancelAndJoin()

            // Act
            val returning = waitingScreen(notifier)

            // Assert
            assertEquals(expected = TWO_OBSERVERS, actual = registry.registered)
            assertEquals(expected = ONE_OBSERVER, actual = registry.registered - registry.disposed)
            returning.cancelAndJoin()
        }

    @Test
    fun `given many screens on many threads, when they join and leave at once, then one observer at most remains`() =
        runTest {
            // Arrange
            val registry = FakeConcurrentObserverRegistry<(Any) -> Unit>()
            val notifier = SnapshotNotifier(dispatcher = Dispatchers.Default, registerWriteObserver = registry.register)

            // Act
            withContext(Dispatchers.Default) {
                repeat(CROWD_COUNT) {
                    launch {
                        repeat(VISITS_PER_SCREEN) {
                            val screen = launch { notifier.applyWritesWhileWaiting() }
                            yield()
                            screen.cancelAndJoin()
                        }
                    }
                }
            }

            // Assert
            assertEquals(expected = NO_OBSERVER, actual = registry.active)
            assertEquals(expected = ONE_OBSERVER, actual = registry.mostActive)
        }

    @Test
    fun `given the lock is held, when a waiting screen is cancelled, then it still leaves once the lock is free`() =
        runTest {
            // Arrange
            val registry = FakeObserverRegistry<(Any) -> Unit>()
            val mutex = Mutex()
            val notifier = SnapshotNotifier(
                dispatcher = StandardTestDispatcher(scheduler = testScheduler),
                registerWriteObserver = registry.register,
                mutex = mutex,
            )
            val screen = waitingScreen(notifier)
            mutex.lock()

            // Act
            screen.cancel()
            runCurrent()
            mutex.unlock()
            screen.join()

            // Assert
            assertEquals(expected = ONE_OBSERVER, actual = registry.disposed)
        }

    @Test
    fun `given the lock is held, when a joining screen is cancelled, then the observer goes with the last`() =
        runTest {
            // Arrange
            val registry = FakeObserverRegistry<(Any) -> Unit>()
            val mutex = Mutex()
            val notifier = SnapshotNotifier(
                dispatcher = StandardTestDispatcher(scheduler = testScheduler),
                registerWriteObserver = registry.register,
                mutex = mutex,
            )
            val staying = waitingScreen(notifier)
            mutex.lock()
            val joining = waitingScreen(notifier)

            // Act
            joining.cancel()
            runCurrent()
            mutex.unlock()
            runCurrent()
            val disposedWhileOneRemains = registry.disposed
            staying.cancelAndJoin()

            // Assert
            assertEquals(expected = NO_OBSERVER, actual = disposedWhileOneRemains)
            assertEquals(expected = ONE_OBSERVER, actual = registry.disposed)
        }

    private fun TestScope.notifierWith(registry: FakeObserverRegistry<(Any) -> Unit>) =
        SnapshotNotifier(
            dispatcher = StandardTestDispatcher(scheduler = testScheduler),
            registerWriteObserver = registry.register,
        )

    private fun TestScope.waitingScreen(notifier: SnapshotNotifier): Job =
        launch { notifier.applyWritesWhileWaiting() }.also { runCurrent() }

    private companion object {
        const val SCREEN_COUNT = 3
        const val CROWD_COUNT = 32
        const val VISITS_PER_SCREEN = 20
        const val NO_OBSERVER = 0
        const val ONE_OBSERVER = 1
        const val TWO_OBSERVERS = 2
    }
}
