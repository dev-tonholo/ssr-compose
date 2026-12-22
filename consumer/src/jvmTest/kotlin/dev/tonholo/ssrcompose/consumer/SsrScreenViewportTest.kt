package dev.tonholo.ssrcompose.consumer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.internal.session.ACCEPTED
import dev.tonholo.ssrcompose.consumer.internal.session.SCREEN
import dev.tonholo.ssrcompose.consumer.testing.ROOT_SIDE_DP
import dev.tonholo.ssrcompose.consumer.testing.awaitControlled
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.hasText
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.consumer.testing.runControlledScene
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Viewport
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.TestScope

private const val PHONE_DENSITY = 2.625f
private const val SIDE = ROOT_SIDE_DP
private const val PADDING_DP = 24
private const val SIBLING_HEIGHT_DP = 48
private const val FIRST_ROOM_DP = 80
private const val LATE_SCREEN_TEXT = "Late screen"
private const val LATE_TEXT_ID = 2
private const val LATE_TEXT_WIDTH_DP = 200f
private const val LATE_TEXT_HEIGHT_DP = 24f
private val LATE_SCREEN_DOCUMENT = documentOf(
    DocumentNode.Text(
        id = LATE_TEXT_ID,
        x = 0f,
        y = 0f,
        width = LATE_TEXT_WIDTH_DP,
        height = LATE_TEXT_HEIGHT_DP,
        text = LATE_SCREEN_TEXT,
        style = plainStyle(),
    ),
)

class SsrScreenViewportTest {
    @Test
    fun `given padding in the screen's modifier, when the screen opens, then the viewport is inside the padding`() {
        // Arrange
        val screen = ViewportScreenUnderTest()

        // Act
        val opened = openedViewports(screen = screen) {
            screen.Content(modifier = Modifier.padding(all = PADDING_DP.dp))
        }

        // Assert
        val inside = SIDE - PADDING_DP * 2
        assertEquals(expected = listOf(Viewport(width = inside, height = inside)), actual = opened)
    }

    @Test
    fun `given a sibling above the screen, when the screen opens, then the viewport is what is left`() {
        // Arrange
        val screen = ViewportScreenUnderTest()

        // Act
        val opened = openedViewports(screen = screen, density = PHONE_DENSITY) {
            Column {
                Box(modifier = Modifier.height(SIBLING_HEIGHT_DP.dp))
                screen.Content()
            }
        }

        // Assert
        assertEquals(expected = listOf(Viewport(width = SIDE, height = SIDE - SIBLING_HEIGHT_DP)), actual = opened)
    }

    @Test
    fun `given no room yet, when the screen gets room, then it connects and opens with that room`() {
        // Arrange
        val screen = ViewportScreenUnderTest()
        var height by mutableStateOf(value = 0.dp)
        var connectionsWithoutRoom = 0

        // Act
        runControlledScene(content = { screen.Content(modifier = Modifier.height(height)) }) { scene ->
            drawAndRun(scene = scene)
            connectionsWithoutRoom = screen.connectionsOpened
            height = FIRST_ROOM_DP.dp
            awaitControlledSent(scene = scene, screen = screen, count = INTRODUCTION_AND_OPEN)
        }

        // Assert
        assertEquals(expected = 0, actual = connectionsWithoutRoom)
        assertEquals(
            expected = listOf(Viewport(width = SIDE, height = FIRST_ROOM_DP.toFloat())),
            actual = screen.openedViewports(),
        )
    }

    @Test
    fun `given a space that changes before the answer, when accepted, then the screen opens with the newest`() {
        // Arrange
        val screen = ViewportScreenUnderTest(answered = false)
        var height by mutableStateOf(value = OLD_HEIGHT_DP.dp)

        // Act
        runControlledScene(content = { screen.Content(modifier = Modifier.height(height)) }) { scene ->
            awaitControlledSent(scene = scene, screen = screen, count = INTRODUCTION_ONLY)
            height = NEW_HEIGHT_DP.dp
            drawAndRun(scene = scene)
            screen.connection.deliver(message = ACCEPTED)
            awaitControlledSent(scene = scene, screen = screen, count = INTRODUCTION_AND_OPEN)
        }

        // Assert
        assertEquals(
            expected = listOf(Viewport(width = SIDE, height = NEW_HEIGHT_DP.toFloat())),
            actual = screen.openedViewports(),
        )
    }

    @Test
    fun `given an unavailable screen and a changed space, when retried, then it opens with the usable space`() {
        // Arrange
        val retriedHeightByNewHeight = mapOf(NEW_HEIGHT_DP to NEW_HEIGHT_DP, 0 to OLD_HEIGHT_DP)

        // Act
        val opened = retriedHeightByNewHeight.mapValues { (newHeight, _) -> openedWhenRetriedAfter(newHeight) }

        // Assert
        val expected = retriedHeightByNewHeight.mapValues { (_, retriedHeight) ->
            listOf(OLD_HEIGHT_DP, retriedHeight).map { height -> Viewport(width = SIDE, height = height.toFloat()) }
        }
        assertEquals(expected = expected, actual = opened)
    }

    @Test
    fun `given a dropped connection, when retried, then it connects only once the loading layout has its room`() {
        // Arrange
        val screen = ViewportScreenUnderTest(problem = ShortProblem)
        var connectionsBeforeLayout = 0

        // Act
        runControlledScene(content = { MinHeightHost(screen = screen) }) { scene ->
            awaitControlledSent(scene = scene, screen = screen, count = INTRODUCTION_AND_OPEN)
            screen.connection.end()
            check(awaitControlled(scene = scene) { screen.retry != null }) { "The connection never ended the screen" }
            checkNotNull(screen.retry).invoke()
            testScheduler.runCurrent()
            connectionsBeforeLayout = screen.connectionsOpened
            check(awaitControlled(scene = scene) { screen.hasReconnectedAndOpened() }) { "The retry never connected" }
        }

        // Assert
        assertEquals(expected = 1, actual = connectionsBeforeLayout)
        assertEquals(expected = listOf(LOADING_ROOM), actual = screen.latestOpenedViewports())
    }

    @Test
    fun `given a retry waiting for its layout, when the old screen answers late, then it sends no second open`() {
        // Arrange
        val oneOpenThenTwo = LATE_ANSWERS.mapValues { 1 to 2 }

        // Act
        val opens = LATE_ANSWERS.mapValues { (_, lateAnswer) -> opensAroundLaterRetry(lateAnswer = lateAnswer) }

        // Assert
        assertEquals(expected = oneOpenThenTwo, actual = opens)
    }

    @Test
    fun `given an error a screen replaced, when its retry is tapped late, then nothing opens again`() {
        // Arrange
        val screen = ViewportScreenUnderTest(problem = ShortProblem)
        var shown = false

        // Act
        runControlledScene(content = { MinHeightHost(screen = screen) }) { scene ->
            val replacedError = errorBehindDecodedScreen(scene = scene, screen = screen)
            replacedError()
            testScheduler.runCurrent()
            shown = awaitControlled(scene = scene) { scene.hasText(text = LATE_SCREEN_TEXT) }
        }

        // Assert
        assertEquals(expected = true, actual = shown)
        assertEquals(expected = 1, actual = screen.openedViewports().size)
    }

    @Test
    fun `given a screen waiting to be measured, when the old error's retry is tapped, then nothing opens again`() {
        // Arrange
        val screen = ViewportScreenUnderTest(problem = ShortProblem)
        var shown = false

        // Act
        runControlledScene(content = { MinHeightHost(screen = screen) }) { scene ->
            val replacedError = errorBehindDecodedScreen(scene = scene, screen = screen, pending = true)
            replacedError()
            testScheduler.runCurrent()
            shown = awaitControlled(scene = scene) { scene.hasText(text = LATE_SCREEN_TEXT) }
        }

        // Assert
        assertEquals(expected = true, actual = shown)
        assertEquals(expected = 1, actual = screen.openedViewports().size)
    }

    @Test
    fun `given a later error with the same reason, when retried, then it opens again`() {
        // Arrange
        val screen = ViewportScreenUnderTest(problem = ShortProblem)

        // Act
        runControlledScene(content = { MinHeightHost(screen = screen) }) { scene ->
            errorBehindDecodedScreen(scene = scene, screen = screen)()
            check(awaitControlled(scene = scene) { scene.hasText(text = LATE_SCREEN_TEXT) }) {
                "The screen never showed"
            }
            screen.retry = null
            screen.deliverUnavailable()
            check(awaitControlled(scene = scene) { screen.retry != null }) { "The later error never showed" }
            checkNotNull(screen.retry).invoke()
            check(awaitControlled(scene = scene) { screen.openedViewports().size > 1 }) { "The retry never opened" }
        }

        // Assert
        assertEquals(expected = 2, actual = screen.openedViewports().size)
    }

    @Test
    fun `given a short problem retried by two taps, when the screen loads, then one open has the loading room`() {
        // Arrange
        val screen = ViewportScreenUnderTest(problem = ShortProblem)

        // Act
        runControlledScene(content = { MinHeightHost(screen = screen) }) { scene ->
            awaitControlledSent(scene = scene, screen = screen, count = INTRODUCTION_AND_OPEN)
            showUnavailable(scene = scene, screen = screen)
            val retry = checkNotNull(screen.retry)
            retry()
            retry()
            check(awaitControlled(scene = scene) { screen.openedViewports().size > 1 }) { "The retry never opened" }
            drawAndRun(scene = scene)
        }

        // Assert
        assertEquals(expected = List(size = 2) { LOADING_ROOM }, actual = screen.openedViewports())
    }
}

private fun openedWhenRetriedAfter(newHeight: Int): List<Viewport> {
    val screen = ViewportScreenUnderTest()
    var height by mutableStateOf(value = OLD_HEIGHT_DP.dp)
    runControlledScene(content = { screen.Content(modifier = Modifier.height(height)) }) { scene ->
        awaitControlledSent(scene = scene, screen = screen, count = INTRODUCTION_AND_OPEN)
        retryAfterUnavailable(scene = scene, screen = screen) { height = newHeight.dp }
    }
    return screen.openedViewports()
}

/**
 * Shows an error, then delivers a screen and waits, without drawing, until the session shows it while the error is
 * still on screen, and returns the retry of that error.
 */
private suspend fun TestScope.errorBehindDecodedScreen(
    scene: ImageComposeScene,
    screen: ViewportScreenUnderTest,
    pending: Boolean = false,
): () -> Unit {
    awaitControlledSent(scene = scene, screen = screen, count = INTRODUCTION_AND_OPEN)
    screen.deliverUnavailable()
    check(awaitControlled(scene = scene) { screen.retry != null }) { "The screen never became unavailable" }
    scene.render().close()
    testScheduler.runCurrent()
    check(!scene.hasInvalidations()) { "The error screen had not settled" }
    val replacedError = checkNotNull(screen.retry)
    screen.deliverDocument(document = LATE_SCREEN_DOCUMENT, pending = pending)
    check(awaitControlled { scene.hasInvalidations() }) { "The decoded screen never reached the composition" }
    return replacedError
}

private fun ViewportScreenUnderTest.hasReconnectedAndOpened(): Boolean =
    connectionsOpened > 1 && latestOpenedViewports().isNotEmpty()

private class LateAnswer(val leavesProblemShowing: Boolean, val deliver: (ViewportScreenUnderTest) -> Unit)

private val LATE_ANSWERS = mapOf(
    "screen" to LateAnswer(leavesProblemShowing = false) { it.deliverDocument(document = SHORT_DOCUMENT) },
    "pending screen" to LateAnswer(leavesProblemShowing = false) {
        it.deliverDocument(document = SHORT_DOCUMENT, pending = true)
    },
    "unavailable" to LateAnswer(leavesProblemShowing = true) {
        it.connection.deliver(message = ProducerMessage.ScreenUnavailable(screen = SCREEN, reason = "Late"))
    },
)

/** The opens before the later retry and after it. */
private fun opensAroundLaterRetry(lateAnswer: LateAnswer): Pair<Int, Int> {
    val screen = ViewportScreenUnderTest(problem = ShortProblem)
    var beforeLaterRetry = 0
    runControlledScene(content = { MinHeightHost(screen = screen) }) { scene ->
        awaitControlledSent(scene = scene, screen = screen, count = INTRODUCTION_AND_OPEN)
        showUnavailable(scene = scene, screen = screen)
        val retry = checkNotNull(screen.retry)
        retry()
        retry()
        testScheduler.runCurrent()
        lateAnswer.deliver(screen)
        awaitHandledFrames(screen = screen)
        drawAndRun(scene = scene)
        beforeLaterRetry = screen.openedViewports().size
        if (!lateAnswer.leavesProblemShowing) showUnavailable(scene = scene, screen = screen)
        retry()
        check(awaitControlled(scene = scene) { screen.openedViewports().size > 1 }) { "The retry never opened" }
    }
    return beforeLaterRetry to screen.openedViewports().size
}
