package dev.tonholo.ssrcompose.contracttests

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import dev.tonholo.ssrcompose.consumer.internal.session.ConsumerSession
import dev.tonholo.ssrcompose.consumer.internal.session.PendingDocument
import dev.tonholo.ssrcompose.consumer.internal.session.SessionState
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.MessageDecodingException
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import dev.tonholo.ssrcompose.producer.Producer
import dev.tonholo.ssrcompose.producer.ProducerLimits
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest

private const val HEADER = "Header"
private const val FOOTER = "Footer"
private const val TICK_PARAM = "tick"
private const val WIDTH_DP = 120f
private const val HEIGHT_DP = 40f
private const val SMALLER_HEIGHT_DP = 20f
private const val MEASURING_ROUNDS = 1
private const val REPORTS_WITH_THE_SHOW = 3
private const val LONGEST_HOLD_SECONDS = 10L
private const val STALE_REVISION = 0L

class ResizedAfterShowContractTest {
    @Test
    fun `given a busy producer, when a shown component resizes at once, then the next update can still be measured`() =
        runTest {
            // Arrange
            var ticks by mutableIntStateOf(value = 0)
            val scene = SceneHold()
            val producer = producerOf {
                scene.Holder()
                Box {
                    TickingComponent(name = HEADER, tick = ticks)
                    TickingComponent(name = FOOTER, tick = ticks)
                }
            }
            lateinit var handled: HandledConnection
            withSession(
                producer = producer,
                clock = testScheduler.timeSource,
                serverSide = { connection -> HandledConnection(delegate = connection).also { handled = it } },
            ) { session ->
                val initial = session.awaitPending()
                session.decline(pending = initial, HEADER to HEIGHT_DP, FOOTER to HEIGHT_DP)
                val shown = session.awaitShown()
                session.reportHandled(revision = shown.revision, shown = true)
                ticks++
                val oneRound = session.awaitPendingAfter(revision = shown.revision)
                session.decline(pending = oneRound, HEADER to SMALLER_HEIGHT_DP)
                val confirmed = session.awaitPendingAfter(revision = oneRound.revision)

                // Act
                scene.whileHeld {
                    session.report(pending = confirmed, FOOTER to HEIGHT_DP)
                    session.confirmPending(revision = confirmed.revision)
                    session.reportHandled(revision = confirmed.revision, shown = true)
                    session.report(pending = confirmed, FOOTER to SMALLER_HEIGHT_DP)
                    handled.revisions.first { revisions ->
                        revisions.count { revision -> revision == confirmed.revision } >= REPORTS_WITH_THE_SHOW
                    }
                    Snapshot.withMutableSnapshot { ticks++ }
                }
                val next = session.awaitPendingAfter(revision = confirmed.revision)
                session.decline(pending = next, HEADER to HEIGHT_DP)
                val asksToMeasure = session.asksToMeasureAfter(revision = next.revision)

                // Assert
                assertEquals(expected = SMALLER_HEIGHT_DP, actual = next.component(name = FOOTER).height)
                assertTrue(actual = asksToMeasure)
            }
        }
}

private fun producerOf(content: @Composable () -> Unit) = Producer {
    limits = ProducerLimits(measuringRounds = MEASURING_ROUNDS)
    catalog(version = CATALOG) {
        screen(name = HOME, content = content)
    }
}

@Composable
private fun TickingComponent(name: String, tick: Int) {
    ConsumerComponent(
        catalogVersion = CatalogVersion(value = CATALOG),
        name = name,
        values = mapOf(TICK_PARAM to DataValue.WholeNumber(value = tick.toLong())),
    )
}

private suspend fun ConsumerSession.awaitPendingAfter(revision: Long): PendingDocument =
    pendingDocument.filterNotNull().first { pending -> pending.revision > revision }

private suspend fun ConsumerSession.asksToMeasureAfter(revision: Long): Boolean =
    state.combine(flow = pendingDocument) { current, pending ->
        when {
            pending != null && pending.revision > revision -> true
            current is SessionState.Showing && current.revision > revision -> false
            else -> null
        }
    }.filterNotNull().first()

private fun ConsumerSession.report(pending: PendingDocument, vararg heights: Pair<String, Float>) = reportMeasurements(
    revision = pending.revision,
    components = heights.map { [name, height] ->
        Measurement(id = pending.component(name = name).id, width = WIDTH_DP, height = height)
    },
)

private fun ConsumerSession.decline(pending: PendingDocument, vararg heights: Pair<String, Float>) {
    report(pending = pending, heights = heights)
    reportHandled(revision = pending.revision, shown = false)
}

private fun PendingDocument.component(name: String): DocumentNode.Component =
    document.root.children.filterIsInstance<DocumentNode.Component>().single { component -> component.name == name }

/** Keeps the producer's scene thread busy while a test sends messages, so that it takes them all at once. */
private class SceneHold {
    private val asked = CompletableDeferred<Unit>()
    private val held = CompletableDeferred<Unit>()
    private val released = CountDownLatch(1)
    private val releasedInTime = CompletableDeferred<Boolean>()

    @Composable
    fun Holder() {
        LaunchedEffect(Unit) {
            asked.await()
            held.complete(value = Unit)
            releasedInTime.complete(value = released.await(LONGEST_HOLD_SECONDS, TimeUnit.SECONDS))
        }
    }

    suspend fun whileHeld(block: suspend () -> Unit) {
        asked.complete(value = Unit)
        held.await()
        try {
            block()
        } finally {
            released.countDown()
        }
        assertTrue(actual = releasedInTime.await(), message = "The scene was held for too long.")
    }
}

/**
 * Records the revision of each message that the producer has handled. The producer takes a message only after it
 * handled the one before, so a stale acknowledgement, which it ignores, follows each message.
 */
private class HandledConnection(private val delegate: Connection) : Connection by delegate {
    private val codec = MessageCodec.json()
    private val staleAcknowledgement = codec.encode(
        message = ConsumerMessage.ScreenApplied(revision = STALE_REVISION, shown = false),
    )
    val revisions = MutableStateFlow(value = emptyList<Long>())

    override val incoming: Flow<ByteArray> = delegate.incoming.transform { frame ->
        emit(value = frame)
        emit(value = staleAcknowledgement)
        val revision = revisionOf(frame = frame) ?: return@transform
        revisions.update { handled -> handled + revision }
    }

    private fun revisionOf(frame: ByteArray): Long? = try {
        when (val message = codec.decodeConsumerMessage(frame = frame)) {
            is ConsumerMessage.ComponentMeasured -> message.revision
            is ConsumerMessage.ScreenApplied -> message.revision
            else -> null
        }
    } catch (_: MessageDecodingException) {
        null
    }
}
