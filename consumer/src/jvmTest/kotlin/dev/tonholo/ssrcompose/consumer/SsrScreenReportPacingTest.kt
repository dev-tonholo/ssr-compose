package dev.tonholo.ssrcompose.consumer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.internal.session.ACCEPTED
import dev.tonholo.ssrcompose.consumer.internal.session.FakeConnection
import dev.tonholo.ssrcompose.consumer.internal.session.SCREEN
import dev.tonholo.ssrcompose.consumer.testing.awaitControlled
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.runSsrScreen
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy

private const val FIRST_REVISION = 1L
private const val CARD_ID = 2
private const val CARD = "Card"
private const val CARD_WIDTH_DP = 100f
private const val FIRST_HEIGHT_DP = 40f
private const val SECOND_HEIGHT_DP = 41f
private val PACING_INTERVAL = 50.milliseconds
private val BETWEEN_SIZES = 20.milliseconds
private val LAST_TICK = 1.milliseconds

class SsrScreenReportPacingTest {
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `given a reported size, when it changes soon after, then the new size waits for the pacing interval`() {
        // Arrange
        val connection = FakeConnection()
        deliverShownCard(connection = connection)
        val height = mutableStateOf(value = FIRST_HEIGHT_DP)
        var beforeInterval = emptyList<Float>()
        var atInterval = emptyList<Float>()

        // Act
        runSsrScreen(connection = connection, bindings = cardBindings(height = height)) { scene ->
            check(awaitControlled(scene = scene) { connection.hasReportedAndApplied() }) {
                "The first size was never reported"
            }
            advanceTimeBy(delayTime = BETWEEN_SIZES)
            height.value = SECOND_HEIGHT_DP
            drawAndRun(scene = scene)
            advanceTimeBy(delayTime = PACING_INTERVAL - BETWEEN_SIZES - LAST_TICK)
            testScheduler.runCurrent()
            beforeInterval = connection.reportedHeights()
            advanceTimeBy(delayTime = LAST_TICK)
            testScheduler.runCurrent()
            atInterval = connection.reportedHeights()
        }

        // Assert
        assertEquals(expected = listOf(FIRST_HEIGHT_DP), actual = beforeInterval)
        assertEquals(expected = listOf(FIRST_HEIGHT_DP, SECOND_HEIGHT_DP), actual = atInterval)
    }
}

private fun deliverShownCard(connection: FakeConnection) {
    val card = componentNode(id = CARD_ID, name = CARD).copy(measured = false)
    connection.deliver(message = ACCEPTED)
    connection.deliver(
        message = ProducerMessage.Screen(
            screen = SCREEN,
            revision = FIRST_REVISION,
            pending = false,
            content = documentOf(card),
        ),
    )
}

private fun cardBindings(height: State<Float>) = ComponentBindings {
    bind(name = CARD) {
        Box(modifier = Modifier.size(width = CARD_WIDTH_DP.dp, height = height.value.dp))
    }
}

private fun FakeConnection.hasReportedAndApplied(): Boolean =
    reportedHeights().isNotEmpty() && messagesAfterIntroduction().any { it is ConsumerMessage.ScreenApplied }

private fun FakeConnection.reportedHeights(): List<Float> = messagesAfterIntroduction()
    .filterIsInstance<ConsumerMessage.ComponentMeasured>()
    .flatMap { message -> message.components }
    .map { measurement -> measurement.height }
