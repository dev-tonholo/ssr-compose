package dev.tonholo.ssrcompose.producer.internal

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import dev.tonholo.ssrcompose.producer.internal.measuring.SendWindow
import dev.tonholo.ssrcompose.producer.testing.LiveScreenTestOptions
import dev.tonholo.ssrcompose.producer.testing.ShownText
import dev.tonholo.ssrcompose.producer.testing.component
import dev.tonholo.ssrcompose.producer.testing.reportOf
import dev.tonholo.ssrcompose.producer.testing.reportUnmeasured
import dev.tonholo.ssrcompose.producer.testing.sent
import dev.tonholo.ssrcompose.producer.testing.shown
import dev.tonholo.ssrcompose.producer.testing.testLiveScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

private const val CARD = "Card"
private const val SECTION = "Section"
private const val CONTENT_SLOT = "content"
private const val MEASURING_ROUNDS = 2
private const val LIMIT = 3
private const val BASE_HEIGHT_DP = 40f
private const val STEP_DP = 10f
private const val SLOT_BASE_WIDTH_DP = 100f
private val HOLD_DURATION = 1.seconds
private val FRAME_WAIT = 100.milliseconds
private const val STATE_WRITES = 10
private const val OTHER_REVISION = 99L
private const val FRAMES_TO_ACKNOWLEDGE = 3
private const val FIRST_RENDER = 1
private const val SECOND_RENDER = 2
private const val STILL_TEXT = "Still"
private val RUNNING_TIME = 1.seconds
private val CATALOG = CatalogVersion(value = "1.0.0")

@OptIn(ExperimentalCoroutinesApi::class)
class LiveScreenWindowTest {
    private val options = LiveScreenTestOptions(window = SendWindow())

    @Test
    fun `given a frame out and ten state writes, when time passes, then nothing renders and no frame is sent`() =
        runTest {
            // Arrange
            var counter by mutableIntStateOf(value = 0)
            var compositions = 0
            val screen = testLiveScreen(options = options) {
                SideEffect { compositions++ }
                ShownText(text = "$counter")
            }

            screen.frames().test {
                awaitItem()

                // Act
                repeat(times = STATE_WRITES) { counter++ }
                advanceUntilIdle()

                // Assert
                assertEquals(expected = FIRST_RENDER, actual = compositions)
                expectNoEvents()
            }
        }

    @Test
    fun `given ten state writes behind a frame out, when it is acknowledged, then one frame shows the latest state`() =
        runTest {
            // Arrange
            var counter by mutableIntStateOf(value = 0)
            var compositions = 0
            val screen = testLiveScreen(options = options) {
                SideEffect { compositions++ }
                ShownText(text = "$counter")
            }

            screen.frames().test {
                val first = awaitItem().sent()
                repeat(times = STATE_WRITES) { counter++ }
                advanceUntilIdle()

                // Act
                screen.applied(revision = first.revision, shown = true)
                val second = awaitItem().shown()

                // Assert
                assertEquals(expected = listOf("$STATE_WRITES"), actual = second.texts)
                assertEquals(expected = SECOND_RENDER, actual = compositions)
                expectNoEvents()
            }
        }

    @Test
    fun `given a frame out, when another revision is acknowledged, then the screen stays closed`() = runTest {
        // Arrange
        var counter by mutableIntStateOf(value = 0)
        val screen = testLiveScreen(options = options) { ShownText(text = "$counter") }

        screen.frames().test {
            awaitItem()
            counter++
            advanceUntilIdle()

            // Act
            screen.applied(revision = OTHER_REVISION, shown = true)
            advanceUntilIdle()

            // Assert
            expectNoEvents()
        }
    }

    @Test
    fun `given a frame out, when a report arrives, then it is applied and the next frame follows the acknowledgement`() =
        runTest {
            // Arrange
            val screen = testLiveScreen(options = options) { ConsumerComponent(catalogVersion = CATALOG, name = CARD) }

            screen.frames().test {
                val first = awaitItem()
                assertFalse(actual = first.component(name = CARD).measured)

                // Act
                screen.reportUnmeasured(frame = first)
                advanceUntilIdle()
                expectNoEvents()
                screen.applied(revision = first.sent().revision, shown = false)
                val second = awaitItem().sent()

                // Assert
                assertFalse(actual = second.pending)
            }
        }

    @Test
    fun `given a screen with no app component, when each frame is acknowledged, then the next one follows`() =
        runTest {
            // Arrange
            var counter by mutableIntStateOf(value = 0)
            val screen = testLiveScreen(options = options) { ShownText(text = "$counter") }

            screen.frames().test {
                // Act
                val texts = (1..FRAMES_TO_ACKNOWLEDGE).map { step ->
                    val frame = awaitItem()
                    counter = step
                    advanceUntilIdle()
                    screen.applied(revision = frame.sent().revision, shown = true)
                    frame.shown().texts.single()
                }

                // Assert
                assertEquals(expected = listOf("0", "1", "2"), actual = texts)
                assertEquals(expected = "$FRAMES_TO_ACKNOWLEDGE", actual = awaitItem().shown().texts.single())
            }
        }

    @Test
    fun `given the round limit reached with a frame out, when it is acknowledged, then the not pending frame follows`() =
        runTest {
            // Arrange
            val screen = sectionScreen()

            screen.frames().test {
                val frame = reportRounds(screen = screen, rounds = LIMIT)

                // Act
                screen.measureSection(frame = frame, step = LIMIT)
                advanceTimeBy(delayTime = FRAME_WAIT)
                expectNoEvents()
                screen.applied(revision = frame.sent().revision, shown = false)
                val forced = awaitItem()

                // Assert
                assertFalse(actual = forced.sent().pending)
            }
        }

    @Test
    fun `given a hold due with a frame out, when it is acknowledged, then one frame releases the hold`() = runTest {
        // Arrange
        val screen = sectionScreen()

        screen.frames().test {
            val held = reportRounds(screen = screen, rounds = LIMIT + 1)
            screen.measureSection(frame = held, step = LIMIT + 1)

            // Act
            advanceTimeBy(delayTime = HOLD_DURATION + FRAME_WAIT)
            expectNoEvents()
            screen.applied(revision = held.sent().revision, shown = false)
            val released = awaitItem()

            // Assert
            assertEquals(
                expected = BASE_HEIGHT_DP + (LIMIT + 1) * STEP_DP,
                actual = released.component(name = SECTION).height,
            )
            expectNoEvents()
        }
    }

    @Test
    fun `given a frame out, when the context changes, then one frame follows the acknowledgement`() = runTest {
        // Arrange
        val screen = testLiveScreen(options = options) { ConsumerComponent(catalogVersion = CATALOG, name = CARD) }

        screen.frames().test {
            val first = awaitItem()

            // Act
            screen.contextChanged()
            advanceUntilIdle()
            expectNoEvents()
            screen.applied(revision = first.sent().revision, shown = false)
            awaitItem()

            // Assert
            expectNoEvents()
        }
    }

    @Test
    fun `given a screen whose effect asks for frames without changing it, when it renders, then nothing more is sent`() =
        runTest {
            // Arrange
            var frames = 0
            val screen = testLiveScreen(options = options) {
                ShownText(text = STILL_TEXT)
                LaunchedEffect(Unit) {
                    while (true) {
                        withFrameNanos {}
                        frames++
                    }
                }
            }

            screen.frames().test {
                val only = awaitItem().sent()

                // Act
                screen.applied(revision = only.revision, shown = true)
                advanceTimeBy(delayTime = RUNNING_TIME)

                // Assert
                assertTrue(actual = frames > 1, message = "the effect got $frames frames")
                expectNoEvents()
                cancelAndIgnoreRemainingEvents()
            }
        }

    private fun TestScope.sectionScreen(): LiveScreen = testLiveScreen(
        options = options.copy(measuringRounds = MEASURING_ROUNDS),
    ) {
        ConsumerComponent(
            catalogVersion = CATALOG,
            name = SECTION,
            slots = mapOf(
                CONTENT_SLOT to {
                    Box(modifier = Modifier.fillMaxWidth().height(height = BASE_HEIGHT_DP.dp))
                },
            ),
        )
    }

    private suspend fun ReceiveTurbine<ScreenFrame>.reportRounds(screen: LiveScreen, rounds: Int): ScreenFrame {
        var latest = awaitItem()
        repeat(times = rounds) { step ->
            screen.measureSection(frame = latest, step = step)
            screen.applied(revision = latest.sent().revision, shown = false)
            latest = awaitItem()
        }
        return latest
    }

    private fun LiveScreen.measureSection(frame: ScreenFrame, step: Int) = measured(
        revision = frame.sent().revision,
        components = listOf(
            frame.reportOf(
                name = SECTION,
                width = SLOT_BASE_WIDTH_DP,
                height = BASE_HEIGHT_DP + step * STEP_DP,
                slots = mapOf(
                    CONTENT_SLOT to SlotSpace(
                        maxWidth = SLOT_BASE_WIDTH_DP + step * STEP_DP,
                        maxHeight = BASE_HEIGHT_DP,
                    ),
                ),
            ),
        ),
    )
}
