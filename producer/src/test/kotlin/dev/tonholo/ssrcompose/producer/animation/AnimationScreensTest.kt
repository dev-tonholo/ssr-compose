package dev.tonholo.ssrcompose.producer.animation

import androidx.compose.runtime.mutableIntStateOf
import dev.tonholo.ssrcompose.producer.internal.scene.sceneDispatcher
import dev.tonholo.ssrcompose.producer.testing.texts
import kotlin.test.Test
import kotlin.test.assertNotEquals
import kotlin.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

class AnimationScreensTest {
    @Test
    fun `given a screen that changes on each frame, when a document is acknowledged, then a changed one follows`() {
        // Arrange
        val screens = AnimationScreens(rows = 1, written = mutableIntStateOf(value = 0), frames = FrameLog())
        val producer = loadProducer(screens = screens.byName(), sceneContext = sceneDispatcher)

        // Act
        val [first, second] = runBlocking(context = Dispatchers.Default) {
            val session = LoadSession(producer = producer, scope = this, ackDelay = Duration.ZERO)
            val opened = session.open(screen = AnimationKind.Text.label)
            session.acknowledge(received = opened)
            val next = withTimeout(timeout = ANSWER_TIMEOUT) { session.receive() }
            session.close()
            listOf(opened, next).map { received -> received.screen.content.root.texts().first() }
        }

        // Assert
        assertNotEquals(illegal = first, actual = second)
    }
}
