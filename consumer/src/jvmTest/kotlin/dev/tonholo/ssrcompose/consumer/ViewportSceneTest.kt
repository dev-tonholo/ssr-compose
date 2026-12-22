package dev.tonholo.ssrcompose.consumer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import dev.tonholo.ssrcompose.consumer.testing.runControlledScene
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class ViewportSceneTest {
    @Test
    fun `given an effect with cleanup to do, when a controlled scene ends, then it ends on the test dispatcher`() {
        // Arrange
        val cleanupsOnTestMain = mutableListOf<Boolean>()

        // Act
        runControlledScene(content = { SlowCleanupEffect(onEnd = cleanupsOnTestMain::add) }) {}

        // Assert
        assertEquals(expected = listOf(true), actual = cleanupsOnTestMain)
    }

    @Test
    fun `given an effect with cleanup to do, when the test is cancelled, then it still ends on the test dispatcher`() {
        // Arrange
        val cleanupsOnTestMain = mutableListOf<Boolean>()

        // Act
        assertFailsWith<CancellationException> {
            runControlledScene(content = { SlowCleanupEffect(onEnd = cleanupsOnTestMain::add) }) { cancel() }
        }

        // Assert
        assertEquals(expected = listOf(true), actual = cleanupsOnTestMain)
    }
}

/** An effect that needs a second of virtual time to end, and then tells whether the test main dispatcher is there. */
@Composable
private fun SlowCleanupEffect(onEnd: (Boolean) -> Unit) {
    LaunchedEffect(Unit) {
        try {
            awaitCancellation()
        } finally {
            withContext(context = NonCancellable) {
                delay(duration = 1.seconds)
                onEnd(isTestMainInstalled())
            }
        }
    }
}

/** Whether [Dispatchers.Main] is a test dispatcher now. Only a real main dispatcher has its own immediate one. */
private fun isTestMainInstalled(): Boolean = Dispatchers.Main.immediate == Dispatchers.Main
