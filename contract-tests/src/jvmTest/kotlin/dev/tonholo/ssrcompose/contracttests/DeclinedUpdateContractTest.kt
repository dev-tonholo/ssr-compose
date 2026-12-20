package dev.tonholo.ssrcompose.contracttests

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import dev.tonholo.ssrcompose.consumer.internal.session.ConsumerSession
import dev.tonholo.ssrcompose.consumer.internal.session.PendingDocument
import dev.tonholo.ssrcompose.consumer.internal.session.SessionState
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val TICKER = "Ticker"
private const val COUNT_PARAM = "count"
private const val UPDATES = 4
private const val DIGIT_WIDTH_DP = 10f
private const val TICKER_HEIGHT_DP = 20f
private const val FRAMES_PER_UPDATE = 2
private const val DIGIT_STEP = 10L

@OptIn(ExperimentalCoroutinesApi::class)
class DeclinedUpdateContractTest {
    @Test
    fun `given a ticker that changes size on every update, when the consumer declines, then one correction is shown`() =
        runTest {
            // Arrange
            val updates = mutableListOf<Update>()

            // Act
            declinedUpdates(updates = updates)

            // Assert
            assertEquals(expected = UPDATES, actual = updates.size)
            updates.forEach { update ->
                assertTrue(actual = update.wasDeclined)
                assertEquals(expected = FRAMES_PER_UPDATE, actual = update.framesSent)
                assertEquals(expected = update.declined.revision + 1, actual = update.corrected.revision)
                assertNull(actual = update.pendingAfter)
            }
            assertEquals(expected = UPDATES, actual = updates.map { it.declined.revision }.toSet().size)
        }

    @Test
    fun `given a declined pending frame, when the correction is shown, then the prepared form is not the shown one`() =
        runTest {
            // Arrange
            val updates = mutableListOf<Update>()

            // Act
            declinedUpdates(updates = updates)

            // Assert
            updates.forEach { update ->
                assertNotSame(illegal = update.declined.confirmed, actual = update.corrected.applied)
                assertNotSame(illegal = update.declined.confirmed, actual = update.declined.applied)
            }
        }
}

private data class Update(
    val declined: PendingDocument,
    val corrected: SessionState.Showing,
    val framesSent: Int,
    val wasDeclined: Boolean,
    val pendingAfter: PendingDocument?,
)

@OptIn(ExperimentalCoroutinesApi::class)
private suspend fun TestScope.declinedUpdates(updates: MutableList<Update>) {
    var count by mutableLongStateOf(value = 1L)
    val producer = producer {
        ConsumerComponent(
            catalogVersion = CatalogVersion(value = CATALOG),
            name = TICKER,
            values = mapOf(COUNT_PARAM to DataValue.WholeNumber(value = count)),
        )
    }
    lateinit var recording: RecordingConnection
    withSession(
        producer = producer,
        clock = testScheduler.timeSource,
        serverSide = { connection -> RecordingConnection(delegate = connection).also { recording = it } },
    ) { session ->
        val initial = session.awaitPending()
        session.answer(pending = initial, count = count)
        var shown = session.awaitShown()
        session.reportHandled(revision = shown.revision, shown = true)
        runCurrent()
        repeat(times = UPDATES) {
            val sentBefore = recording.exchanges.count { it is Exchange.ScreenSent }
            count = count * DIGIT_STEP + 1
            val declined = session.pendingDocument.filterNotNull().first { it.revision > shown.revision }
            val wasDeclined = session.answer(pending = declined, count = count)
            val corrected = session.awaitShownAfter(revision = if (wasDeclined) declined.revision else shown.revision)
            session.reportHandled(revision = corrected.revision, shown = true)
            runCurrent()
            val sent = recording.exchanges.count { it is Exchange.ScreenSent } - sentBefore
            updates += Update(
                declined = declined,
                corrected = corrected,
                framesSent = sent,
                wasDeclined = wasDeclined,
                pendingAfter = session.pendingDocument.value,
            )
            assertIs<SessionState.Showing>(value = session.state.value)
            shown = corrected
        }
    }
}

/**
 * Measures the ticker for [count], and confirms [pending] when the size is the one the document holds, or declines
 * it otherwise. Returns whether it declined.
 */
private suspend fun ConsumerSession.answer(pending: PendingDocument, count: Long): Boolean {
    val ticker = pending.document.root.children.filterIsInstance<DocumentNode.Component>().single()
    val size = Measurement(
        id = ticker.id,
        width = count.toString().length * DIGIT_WIDTH_DP,
        height = TICKER_HEIGHT_DP,
    )
    reportMeasurements(revision = pending.revision, components = listOf(size))
    val declined = ticker.width != size.width || ticker.height != size.height
    if (declined) {
        reportHandled(revision = pending.revision, shown = false)
    } else {
        confirmPending(revision = pending.revision)
        reportHandled(revision = pending.revision, shown = true)
    }
    return declined
}
