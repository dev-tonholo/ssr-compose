package dev.tonholo.ssrcompose.consumer

import dev.tonholo.ssrcompose.consumer.testing.desktopMain
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertFailsWith
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

class ViewportSceneTest {
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `given a main dispatcher left on a test one, when a desktop scene asks for it, then it fails at once`() {
        // Arrange
        Dispatchers.setMain(dispatcher = StandardTestDispatcher())
        try {
            // Act
            val failure = assertFailsWith<IllegalStateException> { desktopMain() }

            // Assert
            assertContains(charSequence = failure.message.orEmpty(), other = "test dispatcher")
        } finally {
            Dispatchers.resetMain()
        }
    }
}
