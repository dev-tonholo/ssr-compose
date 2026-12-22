package dev.tonholo.ssrcompose.consumer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.internal.session.ACCEPTED
import dev.tonholo.ssrcompose.consumer.internal.session.APP
import dev.tonholo.ssrcompose.consumer.internal.session.CATALOG_VERSION
import dev.tonholo.ssrcompose.consumer.internal.session.FakeConnection
import dev.tonholo.ssrcompose.consumer.internal.session.SCREEN
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.renderUntil
import dev.tonholo.ssrcompose.consumer.testing.withDesktopScene
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

private const val REVISION = 1L
private const val CARD_ID = 3
private const val CARD = "Card"
private const val OTHER_SCREEN = "profile"
private const val WIDTH_DP = 100f
private const val HEIGHT_DP = 40f
private const val DIFFERENT_HEIGHT_DP = 41f
private const val LATER_FRAMES = 3

class SsrScreenReplacedWhileHiddenTest {
    @Test
    fun `given a measured pending screen, when it is replaced while hidden, then its component is disposed`() {
        // Arrange
        val connection = FakeConnection()
        deliverPendingCard(connection = connection)
        var created = 0
        var disposed = 0
        val bindings = ComponentBindings {
            bind(CARD) {
                remember { created++ }
                DisposableEffect(Unit) { onDispose { disposed++ } }
                Box(modifier = Modifier.size(width = WIDTH_DP.dp, height = DIFFERENT_HEIGHT_DP.dp))
            }
        }
        var screen by mutableStateOf(value = SCREEN)
        val host = GoneHost()

        // Act
        var answered = false
        var livesBefore = emptyList<Int>()
        var livesAfter = emptyList<Int>()
        runBlocking(context = Dispatchers.Main) {
            withDesktopScene(context = coroutineContext) { scene ->
                scene.setContent {
                    host.Host {
                        SsrScreen(
                            screen = screen,
                            bindings = bindings,
                            catalogVersion = CATALOG_VERSION,
                            connection = { if (screen == SCREEN) connection else FakeConnection() },
                            app = APP,
                        )
                    }
                }
                answered = scene.renderUntil {
                    connection.messagesAfterIntroduction().any { it is ConsumerMessage.ScreenApplied }
                }
                host.measures = false
                scene.render().close()
                livesBefore = listOf(created, disposed)
                screen = OTHER_SCREEN
                repeat(times = LATER_FRAMES) { scene.render().close() }
                livesAfter = listOf(created, disposed)
            }
        }

        // Assert
        assertTrue(actual = answered)
        assertEquals(expected = listOf(1, 0), actual = livesBefore)
        assertEquals(expected = listOf(1, 1), actual = livesAfter)
    }

    private fun deliverPendingCard(connection: FakeConnection) {
        val card = componentNode(id = CARD_ID, name = CARD).copy(
            width = WIDTH_DP,
            height = HEIGHT_DP,
            measured = false,
        )
        connection.deliver(message = ACCEPTED)
        connection.deliver(
            message = ProducerMessage.Screen(
                screen = SCREEN,
                revision = REVISION,
                pending = true,
                content = documentOf(card),
            ),
        )
    }
}
