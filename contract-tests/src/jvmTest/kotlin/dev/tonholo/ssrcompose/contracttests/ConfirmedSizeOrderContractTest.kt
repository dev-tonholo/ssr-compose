package dev.tonholo.ssrcompose.contracttests

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.MessageDecodingException
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val GREETING = "Greeting"
private const val TICK_PARAM = "tick"
private const val FIRST_WIDTH_DP = 120f
private const val FIRST_HEIGHT_DP = 40f
private const val GROWTH_DP = 4f

@OptIn(ExperimentalCoroutinesApi::class)
class ConfirmedSizeOrderContractTest {
    @Test
    fun `given a confirming size still waiting, when a newer one is measured, then it follows the acknowledgement`() =
        runTest {
            // Arrange
            var ticks by mutableIntStateOf(value = 0)
            val producer = producer {
                ConsumerComponent(
                    catalogVersion = CatalogVersion(value = CATALOG),
                    name = GREETING,
                    values = mapOf(TICK_PARAM to DataValue.Text(value = ticks.toString())),
                )
            }
            val answerSent = CompletableDeferred<Unit>()
            var holdAnswers = false
            val received = mutableListOf<ConsumerMessage>()
            withSession(
                producer = producer,
                clock = testScheduler.timeSource,
                serverSide = { connection -> ReceivingConnection(delegate = connection, received = received) },
                clientSide = { connection ->
                    SlowAnswerConnection(delegate = connection) { if (holdAnswers) answerSent.await() }
                },
            ) { session ->
                val initial = session.awaitPending()
                val first = Measurement(
                    id = initial.document.root.component().id,
                    width = FIRST_WIDTH_DP,
                    height = FIRST_HEIGHT_DP,
                )
                session.reportMeasurements(revision = initial.revision, components = listOf(first))
                session.reportHandled(revision = initial.revision, shown = false)
                val shown = session.awaitShown()
                holdAnswers = true
                session.reportHandled(revision = shown.revision, shown = true)
                runCurrent()
                ticks++
                val tick = session.pendingDocument.filterNotNull().first { it.revision > shown.revision }
                val node = tick.document.root.component()
                val confirming = Measurement(id = node.id, width = node.width, height = node.height)
                val newer = confirming.copy(height = confirming.height + GROWTH_DP)
                session.reportMeasurements(revision = tick.revision, components = listOf(confirming))

                // Act
                session.confirmPending(revision = tick.revision)
                session.reportMeasurements(revision = tick.revision, components = listOf(newer))
                session.reportHandled(revision = tick.revision, shown = true)
                answerSent.complete(value = Unit)
                session.awaitShownAfter(revision = tick.revision)

                // Assert
                assertEquals(
                    expected = listOf(
                        ConsumerMessage.ComponentMeasured(revision = tick.revision, components = listOf(confirming)),
                        ConsumerMessage.ScreenApplied(revision = tick.revision, shown = true),
                        ConsumerMessage.ComponentMeasured(revision = tick.revision, components = listOf(newer)),
                    ),
                    actual = received.filter { message -> message.revision() == tick.revision },
                )
            }
        }
}

/** Delivers every frame, and then keeps the sender of a `ScreenApplied` waiting in [afterAnswer]. */
private class SlowAnswerConnection(
    private val delegate: Connection,
    private val afterAnswer: suspend () -> Unit,
) : Connection by delegate {
    override suspend fun send(frame: ByteArray) {
        delegate.send(frame = frame)
        if (decodeOrNull(frame = frame) is ConsumerMessage.ScreenApplied) afterAnswer()
    }
}

private class ReceivingConnection(
    private val delegate: Connection,
    private val received: MutableList<ConsumerMessage>,
) : Connection by delegate {
    override val incoming: Flow<ByteArray> = delegate.incoming.onEach { frame ->
        decodeOrNull(frame = frame)?.let { message -> received.add(element = message) }
    }
}

private fun decodeOrNull(frame: ByteArray): ConsumerMessage? = try {
    MessageCodec.json().decodeConsumerMessage(frame = frame)
} catch (_: MessageDecodingException) {
    null
}

private fun ConsumerMessage.revision(): Long? = when (this) {
    is ConsumerMessage.ComponentMeasured -> revision
    is ConsumerMessage.ScreenApplied -> revision
    else -> null
}

private fun DocumentNode.Box.component(): DocumentNode.Component =
    children.filterIsInstance<DocumentNode.Component>().single()
