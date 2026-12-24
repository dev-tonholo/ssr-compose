package dev.tonholo.ssrcompose.producer.internal

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.cash.turbine.test
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.message.ActionId
import dev.tonholo.ssrcompose.producer.ConsumerFonts
import dev.tonholo.ssrcompose.producer.LocalSwitcher
import dev.tonholo.ssrcompose.producer.internal.measuring.SendWindow
import dev.tonholo.ssrcompose.producer.testing.FakeMeasuringObserver
import dev.tonholo.ssrcompose.producer.testing.LiveScreenTestOptions
import dev.tonholo.ssrcompose.producer.testing.ShownText
import dev.tonholo.ssrcompose.producer.testing.TapCounter
import dev.tonholo.ssrcompose.producer.testing.Tappable
import dev.tonholo.ssrcompose.producer.testing.liveSetup
import dev.tonholo.ssrcompose.producer.testing.sent
import dev.tonholo.ssrcompose.producer.testing.shown
import dev.tonholo.ssrcompose.producer.testing.tapActions
import dev.tonholo.ssrcompose.producer.testing.testLiveScreen
import dev.tonholo.ssrcompose.producer.testing.texts
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

private const val SIZE_DP = 100
private const val NARROW_PX = 321
private const val SHORT_DP = 20
private const val TALL_DP = 60

@OptIn(ExperimentalCoroutinesApi::class)
class LiveScreenTriggerTest {
    private val observer = FakeMeasuringObserver()
    private val options = LiveScreenTestOptions(window = SendWindow(), measuringObserver = observer)

    @Test
    fun `given two triggers queued together, when the lambda captured a value, then both count`() = runTest {
        // Arrange
        val screen = testLiveScreen(options = options) { TapCounter() }

        screen.frames().test {
            val first = awaitItem().sent()
            screen.applied(revision = first.revision, shown = true)
            val tap = first.document.root.tapActions().single()

            // Act
            screen.trigger(action = tap)
            screen.trigger(action = tap)

            // Assert
            assertEquals(expected = listOf("Tapped 2 times"), actual = awaitItem().shown().texts)
        }
    }

    @Test
    fun `given a frame out, when triggers arrive, then they run and one screen follows the acknowledgement`() =
        runTest {
            // Arrange
            var runs = 0
            val screen = testLiveScreen(options = options) {
                TapCounter()
                Tappable { runs++ }
            }

            screen.frames().test {
                val first = awaitItem().sent()
                val [counter, recorder] = first.document.root.tapActions()

                // Act
                screen.trigger(action = counter)
                screen.trigger(action = recorder)
                advanceUntilIdle()
                assertEquals(expected = 1, actual = runs)
                expectNoEvents()
                screen.applied(revision = first.revision, shown = true)

                // Assert
                assertEquals(expected = listOf("Tapped 1 times"), actual = awaitItem().shown().texts)
                expectNoEvents()
            }
        }

    @Test
    fun `given two different clicks, when both are triggered, then they run in the order they arrived`() = runTest {
        // Arrange
        val ran = mutableListOf<String>()
        val screen = testLiveScreen(options = options) {
            Tappable { ran += "first" }
            Tappable { ran += "second" }
        }

        screen.frames().test {
            val [first, second] = awaitItem().sent().document.root.tapActions()

            // Act
            screen.trigger(action = second)
            screen.trigger(action = first)
            advanceUntilIdle()

            // Assert
            assertEquals(expected = listOf("second", "first"), actual = ran)
        }
    }

    @Test
    fun `given a tap that starts other work, when two taps are queued, then that work runs before the second`() =
        runTest {
            // Arrange
            val ran = mutableListOf<String>()
            val screen = testLiveScreen(options = options) {
                Tappable {
                    ran += "tap"
                    backgroundScope.launch { ran += "other work" }
                }
            }

            screen.frames().test {
                val tap = awaitItem().sent().document.root.tapActions().single()

                // Act
                screen.trigger(action = tap)
                screen.trigger(action = tap)
                advanceUntilIdle()

                // Assert
                assertEquals(expected = listOf("tap", "other work", "tap", "other work"), actual = ran)
            }
        }

    @Test
    fun `given a setup that arrives while a tap runs, when the next frame leaves, then it has both`() = runTest {
        // Arrange
        var taps by mutableIntStateOf(value = 0)
        lateinit var screen: LiveScreen
        screen = testLiveScreen(options = options) {
            Tappable {
                taps++
                backgroundScope.launch { screen.resize(setup = liveSetup().copy(widthPx = NARROW_PX)) }
            }
            ShownText(text = "$taps")
        }

        screen.frames().test {
            val first = awaitItem().sent()
            screen.applied(revision = first.revision, shown = true)

            // Act
            screen.trigger(action = first.document.root.tapActions().single())
            val next = awaitItem().sent()

            // Assert
            assertEquals(expected = listOf("1"), actual = next.document.root.texts())
            assertEquals(expected = NARROW_PX.toFloat(), actual = next.document.root.width)
            screen.applied(revision = next.revision, shown = true)
            advanceUntilIdle()
            expectNoEvents()
        }
    }

    @Test
    fun `given an effect changed a lambda, when triggered, then the newest lambda runs`() = runTest {
        // Arrange
        var version by mutableIntStateOf(value = 1)
        val change = CompletableDeferred<Unit>()
        val ran = mutableListOf<Int>()
        val screen = testLiveScreen(options = options) {
            val current = version
            LaunchedEffect(Unit) {
                change.await()
                version = 2
            }
            Box(
                modifier = Modifier.size(SIZE_DP.dp).semantics {
                    onClick {
                        ran += current
                        true
                    }
                },
            )
        }

        screen.frames().test {
            val tap = awaitItem().sent().document.root.tapActions().single()
            screen.trigger(action = tap)
            advanceUntilIdle()
            change.complete(Unit)
            advanceUntilIdle()

            // Act
            screen.trigger(action = tap)
            advanceUntilIdle()

            // Assert
            assertEquals(expected = listOf(1, 2), actual = ran)
        }
    }

    @Test
    fun `given an action of a node that is now disabled, when triggered, then nothing runs`() = runTest {
        // Arrange
        var enabled by mutableStateOf(value = true)
        var runs = 0
        val screen = testLiveScreen(options = options) { Tappable(enabled = enabled) { runs++ } }

        screen.frames().test {
            val tap = awaitItem().sent().document.root.tapActions().single()
            enabled = false

            // Act
            screen.trigger(action = tap)
            advanceUntilIdle()

            // Assert
            assertEquals(expected = 0, actual = runs)
            assertEquals(expected = listOf(tap), actual = observer.ignoredActions)
        }
    }

    @Test
    fun `given a shown screen, when a trigger for an unknown action arrives, then the screen is not read again`() =
        runTest {
            // Arrange
            var reads = 0
            val counted = options.copy(
                fonts = {
                    reads++
                    ConsumerFonts()
                },
            )
            val screen = testLiveScreen(options = counted) { Tappable {} }

            screen.frames().test {
                screen.applied(revision = awaitItem().sent().revision, shown = true)
                advanceUntilIdle()
                val readsWhenShown = reads

                // Act
                screen.trigger(action = ActionId(value = "unknown"))
                advanceUntilIdle()

                // Assert
                assertEquals(expected = readsWhenShown, actual = reads)
            }
        }

    @Test
    fun `given a switch and a trigger queued together, when they run, then the click sees the switched layout`() =
        runTest {
            // Arrange
            var top = 0f
            var seen = 0f
            val screen = testLiveScreen {
                Column {
                    LocalSwitcher(variants = 2) { variant ->
                        Box(modifier = Modifier.size(if (variant == 0) SHORT_DP.dp else TALL_DP.dp))
                    }
                    Box(modifier = Modifier.onPlaced { coordinates -> top = coordinates.positionInParent().y }) {
                        Tappable { seen = top }
                    }
                }
            }

            screen.frames().test {
                val first = awaitItem().sent()
                val switcher = first.switcher()
                val tap = first.document.root.tapActions().single()

                // Act
                screen.select(variants = mapOf(switcher.id to 1))
                screen.trigger(action = tap)
                advanceUntilIdle()

                // Assert
                assertEquals(expected = TALL_DP.toFloat(), actual = seen)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `given a variant the switcher does not have, when selected, then the screen is left as it is`() = runTest {
        // Arrange
        val screen = testLiveScreen {
            LocalSwitcher(variants = 2) { Box(modifier = Modifier.size(SHORT_DP.dp)) }
        }

        screen.frames().test {
            val switcher = awaitItem().sent().switcher()

            // Act
            screen.select(variants = mapOf(switcher.id to 2))
            advanceUntilIdle()

            // Assert
            expectNoEvents()
        }
    }

    private fun ScreenFrame.Sent.switcher(): DocumentNode.Switcher =
        document.root.children.filterIsInstance<DocumentNode.Switcher>().single()
}
