package dev.tonholo.ssrcompose.consumer.internal.screen

import androidx.compose.runtime.mutableStateOf
import dev.tonholo.ssrcompose.consumer.testing.composeWithFrames
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CompletableDeferred

private const val FIRST_REVISION = 3L
private const val SECOND_REVISION = 4L

private data class Handled(val revision: Long, val shown: Boolean)

private fun MutableList<Handled>.recorder(): (Long, Boolean) -> Unit = { revision, shown ->
    this += Handled(revision = revision, shown = shown)
}

class HandledEffectTest {
    @Test
    fun `given a composed revision that is never drawn, when frames run, then it is not handled`() {
        // Arrange
        val handled = mutableListOf<Handled>()
        val drawn = CompletableDeferred<Unit>()

        // Act
        composeWithFrames(
            content = { HandledEffect(revision = FIRST_REVISION, drawn = drawn, onHandled = handled.recorder()) },
        ) { frames ->
            frames.tick()
            frames.tick()
            frames.tick()
        }

        // Assert
        assertEquals(expected = emptyList(), actual = handled)
    }

    @Test
    fun `given a drawn revision, when no frame runs after the draw, then it is not handled`() {
        // Arrange
        val handled = mutableListOf<Handled>()
        val drawn = CompletableDeferred<Unit>()
        var handledBeforeNextFrame: List<Handled>? = null

        // Act
        composeWithFrames(
            content = { HandledEffect(revision = FIRST_REVISION, drawn = drawn, onHandled = handled.recorder()) },
        ) { frames ->
            frames.tick()
            drawn.complete(value = Unit)
            frames.runEffects()
            handledBeforeNextFrame = handled.toList()
        }

        // Assert
        assertEquals(expected = emptyList(), actual = handledBeforeNextFrame)
    }

    @Test
    fun `given a drawn revision, when the next frame runs, then it is handled as shown once`() {
        // Arrange
        val handled = mutableListOf<Handled>()
        val drawn = CompletableDeferred<Unit>()

        // Act
        composeWithFrames(
            content = { HandledEffect(revision = FIRST_REVISION, drawn = drawn, onHandled = handled.recorder()) },
        ) { frames ->
            frames.tick()
            drawn.complete(value = Unit)
            frames.tick()
            frames.tick()
        }

        // Assert
        assertEquals(expected = listOf(Handled(revision = FIRST_REVISION, shown = true)), actual = handled)
    }

    @Test
    fun `given a handled revision, when a newer one is drawn and a frame runs, then it is handled too`() {
        // Arrange
        val handled = mutableListOf<Handled>()
        val firstDrawn = CompletableDeferred<Unit>().apply { complete(value = Unit) }
        val secondDrawn = CompletableDeferred<Unit>()
        val current = mutableStateOf(value = FIRST_REVISION to firstDrawn)

        // Act
        composeWithFrames(
            content = {
                [val revision, val drawn] = current.value
                HandledEffect(revision = revision, drawn = drawn, onHandled = handled.recorder())
            },
        ) { frames ->
            frames.tick()
            frames.tick()
            current.value = SECOND_REVISION to secondDrawn
            frames.tick()
            secondDrawn.complete(value = Unit)
            frames.tick()
            frames.tick()
        }

        // Assert
        val expected = listOf(
            Handled(revision = FIRST_REVISION, shown = true),
            Handled(revision = SECOND_REVISION, shown = true),
        )
        assertEquals(expected = expected, actual = handled)
    }
}
