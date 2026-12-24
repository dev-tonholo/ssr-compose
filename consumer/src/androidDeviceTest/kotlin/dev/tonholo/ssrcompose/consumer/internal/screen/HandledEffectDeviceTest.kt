package dev.tonholo.ssrcompose.consumer.internal.screen

import android.view.Choreographer
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import dev.tonholo.ssrcompose.consumer.testing.SLOT_WAIT_TIMEOUT_MILLIS
import kotlin.test.assertEquals
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule
import org.junit.Test

private const val REVISION = 3L
private const val FRAME_START = "frame starts"
private const val HANDLED = "revision $REVISION handled, shown = true"
private const val FRAME_END = "frame ends"
private const val NEXT_FRAME = "next frame"

class HandledEffectDeviceTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<String>()
    private val drawn = CompletableDeferred<Unit>()

    @Test
    fun given_a_drawn_revision__when_the_next_frame_starts__then_it_is_handled_once_in_that_frame() {
        // Arrange
        composeRule.setContent { RecordedHandledEffect() }
        composeRule.waitForIdle()
        val nextFrameRan = CompletableDeferred<Unit>()

        // Act
        val eventsAfterDraw = composeRule.runOnUiThread {
            onFrame {
                events += FRAME_START
                onFrame {
                    events += NEXT_FRAME
                    nextFrameRan.complete(value = Unit)
                }
            }
            drawn.complete(value = Unit)
            onFrame { events += FRAME_END }
            events.toList()
        }
        composeRule.waitUntil(timeoutMillis = SLOT_WAIT_TIMEOUT_MILLIS) { nextFrameRan.isCompleted }

        // Assert
        assertEquals(expected = emptyList(), actual = eventsAfterDraw)
        assertEquals(
            expected = listOf(FRAME_START, HANDLED, FRAME_END, NEXT_FRAME),
            actual = composeRule.runOnUiThread { events.toList() },
        )
    }

    @Test
    fun given_a_drawn_revision__when_its_content_leaves_before_the_next_frame__then_it_is_not_handled() {
        // Arrange
        composeRule.runOnUiThread {
            val view = ComposeView(context = composeRule.activity)
            view.setContent { RecordedHandledEffect() }
            composeRule.activity.setContentView(view)
        }
        composeRule.waitForIdle()
        val secondFrameRan = CompletableDeferred<Unit>()

        // Act
        composeRule.runOnUiThread {
            drawn.complete(value = Unit)
            composeRule.activity.setContentView(View(composeRule.activity))
            onFrame { onFrame { secondFrameRan.complete(value = Unit) } }
        }
        composeRule.waitUntil(timeoutMillis = SLOT_WAIT_TIMEOUT_MILLIS) { secondFrameRan.isCompleted }

        // Assert
        assertEquals(expected = emptyList(), actual = composeRule.runOnUiThread { events.toList() })
    }

    @Composable
    private fun RecordedHandledEffect() {
        HandledEffect(
            revision = REVISION,
            drawn = drawn,
            onHandled = { revision, shown -> events += "revision $revision handled, shown = $shown" },
        )
    }
}

/** Runs [action] at the start of the next frame. */
private fun onFrame(action: () -> Unit) = Choreographer.getInstance().postFrameCallback { action() }
