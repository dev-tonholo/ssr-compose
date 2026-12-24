package dev.tonholo.ssrcompose.contracttests

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.Viewport
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageDecodingException
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import dev.tonholo.ssrcompose.producer.LocalConsumer
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

private const val ROWS = 8
private const val ONE_REPORT_PER_SECOND = 1
private const val ALL_REPORTS = 30
private const val TALL_HEIGHT_DP = 60f
private const val TEXT_SP = 14
private const val MISMATCHED = "Anything"
private val RESIZED = Viewport(width = 300f, height = 500f)

@OptIn(ExperimentalCoroutinesApi::class)
class ScreenPatchContractTest {
    @Test
    fun `given a confirmed pending screen, when it changes, then the patch fits the confirmed form`() = runTest {
        // Arrange
        val server = CounterServer()

        // Act
        val change = changeAfterConfirmedShow(server = server, measurementsPerSecond = ALL_REPORTS)

        // Assert
        val patch = assertIs<ProducerMessage.ScreenPatch>(value = change.message)
        assertEquals(expected = change.confirmedRevision, actual = patch.base)
        assertTrue(actual = patch.content.nodes.none { node -> node.id == change.componentId })
    }

    @Test
    fun `given a shown screen the producer cannot match, when it changes, then the patch fits what the device shows`() =
        runTest {
            // Arrange
            val server = CounterServer()

            // Act
            val change = changeAfterConfirmedShow(server = server, measurementsPerSecond = ONE_REPORT_PER_SECOND)

            // Assert
            val patch = assertIs<ProducerMessage.ScreenPatch>(value = change.message)
            assertEquals(expected = change.confirmedRevision, actual = patch.base)
            assertContains(
                iterable = patch.content.nodes.map { node -> node.id },
                element = change.componentId,
                message = "the device shows the component as measured and the server does not",
            )
        }

    @Test
    fun `given PatchNotApplied, when received, then the same revision is sent whole, and once`() = runTest {
        // Arrange
        var title by mutableIntStateOf(value = 0)
        val producer = producer { Rows(title = title) }
        lateinit var recording: RecordingConnection
        withSession(
            producer = producer,
            clock = testScheduler.timeSource,
            serverSide = { connection -> RecordingConnection(delegate = connection).also { recording = it } },
            clientSide = { connection -> RefusalSentTwice(delegate = connection) },
        ) { session ->
            val first = session.awaitShown()
            session.reportHandled(revision = first.revision, shown = true)
            recording.awaitRecorded(exchange = Exchange.AppliedReceived(revision = first.revision))
            session.reportMismatch(revision = first.revision, component = MISMATCHED)

            // Act
            title++
            val whole = session.awaitShownAfter(revision = first.revision)
            session.reportHandled(revision = whole.revision, shown = true)
            recording.awaitRecorded(exchange = Exchange.AppliedReceived(revision = whole.revision))
            title++
            recording.awaitSentAfter(revision = whole.revision)

            // Assert
            val sent = recording.messages().drop(n = 1).map { message -> message.summary() }
            assertEquals(
                expected = listOf(
                    "Screen ${first.revision}",
                    "Patch ${whole.revision}",
                    "Screen ${whole.revision}",
                    "Patch ${whole.revision + 1}",
                ),
                actual = sent,
            )
        }
    }

    @Test
    fun `given a problem after a screen was acknowledged, when the server changes, then the next screen is shown`() =
        runTest {
            // Arrange
            var title by mutableIntStateOf(value = 0)
            val producer = producer { Rows(title = title) }
            lateinit var recording: RecordingConnection
            withSession(
                producer = producer,
                clock = testScheduler.timeSource,
                serverSide = { connection -> RecordingConnection(delegate = connection).also { recording = it } },
            ) { session ->
                val first = session.awaitShown()
                session.reportHandled(revision = first.revision, shown = true)
                recording.awaitRecorded(exchange = Exchange.AppliedReceived(revision = first.revision))
                session.reportMismatch(revision = first.revision, component = MISMATCHED)

                // Act
                title++
                val next = awaitOrFail(message = "the screen stayed on the problem") {
                    session.awaitShownAfter(revision = first.revision)
                }

                // Assert
                assertContains(iterable = next.document.root.texts(), element = "Title 1")
            }
        }

    @Test
    fun `given a resize that changes every row, when sent, then it is whole`() = runTest {
        // Arrange
        val producer = producer { FullWidthRows() }
        val space = FakeScreenSpace()
        lateinit var recording: RecordingConnection
        withSession(
            producer = producer,
            screenSpace = space,
            serverSide = { connection -> RecordingConnection(delegate = connection).also { recording = it } },
        ) { session ->
            val first = session.awaitShown()
            session.reportHandled(revision = first.revision, shown = true)

            // Act
            space.room = RESIZED
            Snapshot.sendApplyNotifications()
            val resized = session.awaitShownAfter(revision = first.revision)

            // Assert
            assertIs<ProducerMessage.Screen>(value = recording.messages().last())
            assertEquals(expected = RESIZED.width, actual = resized.document.root.width)
        }
    }

    @Test
    fun `given a pending patch, when a report with another size names it, then the next revision is laid out with it`()
    = runTest {
        // Arrange
        val server = CounterServer()
        lateinit var recording: RecordingConnection
        withSession(
            producer = producer { server.Screen() },
            clock = testScheduler.timeSource,
            serverSide = { connection -> RecordingConnection(delegate = connection).also { recording = it } },
        ) { session ->
            val shown = session.measureFirstScreen()
            session.reportHandled(revision = shown.revision, shown = true)
            server.count++
            val pending = session.awaitPendingFrom(revision = shown.revision)
            assertIs<ProducerMessage.ScreenPatch>(value = recording.messages().last())
            val component = pending.document.root.components().single()
            val tall = measurement(id = component.id, height = TALL_HEIGHT_DP)

            // Act
            session.reportMeasurements(revision = pending.revision, components = listOf(tall))
            session.reportHandled(revision = pending.revision, shown = false)
            val next = awaitOrFail(message = "no revision followed the report that names the patch") {
                session.awaitShownAfter(revision = pending.revision)
            }

            // Assert
            assertEquals(
                expected = TALL_HEIGHT_DP,
                actual = next.document.root.components().single().height,
            )
        }
    }
}

private class Change(val confirmedRevision: Long, val componentId: Int, val message: ProducerMessage)

/**
 * Confirms and shows a pending screen, changes a text before the acknowledgement leaves, and returns what the producer
 * sends next. With [measurementsPerSecond] at one, the report of the confirmed size is held back by the rate limit.
 */
@OptIn(ExperimentalCoroutinesApi::class)
private suspend fun TestScope.changeAfterConfirmedShow(server: CounterServer, measurementsPerSecond: Int): Change {
    lateinit var recording: RecordingConnection
    lateinit var change: Change
    withSession(
        producer = limitedProducer(measurementsPerSecond = measurementsPerSecond) { server.Screen() },
        clock = testScheduler.timeSource,
        serverSide = { connection -> RecordingConnection(delegate = connection).also { recording = it } },
    ) { session ->
        val shown = session.measureFirstScreen()
        session.reportHandled(revision = shown.revision, shown = true)
        server.count++
        val pending = session.awaitPendingFrom(revision = shown.revision)
        val component = pending.document.root.components().single()
        session.reportMeasurements(
            revision = pending.revision,
            components = listOf(measurement(id = component.id)),
        )
        session.confirmPending(revision = pending.revision)
        server.title++
        session.reportHandled(revision = pending.revision, shown = true)
        change = Change(
            confirmedRevision = pending.revision,
            componentId = component.id,
            message = recording.awaitSentAfter(revision = pending.revision),
        )
    }
    return change
}

/** A title, some rows that never change, and one component with a count. */
private class CounterServer {
    var title by mutableIntStateOf(value = 0)
    var count by mutableIntStateOf(value = 0)

    @Composable
    fun Screen() {
        Column {
            Rows(title = title)
            ConsumerComponent(
                catalogVersion = CatalogVersion(value = CATALOG),
                name = PATCH_COUNTER,
                values = mapOf(PATCH_COUNT_PARAM to DataValue.WholeNumber(value = count.toLong())),
            )
        }
    }
}

@Composable
private fun Rows(title: Int) {
    Column {
        ServerText(text = "Title $title")
        repeat(times = ROWS) { row -> ServerText(text = "Row $row") }
    }
}

@Composable
private fun FullWidthRows() {
    val style = TextStyle(fontFamily = LocalConsumer.current.fonts.default, fontSize = TEXT_SP.sp)
    Column {
        repeat(times = ROWS) { row ->
            ScaledBasicText(text = "Row $row", modifier = Modifier.fillMaxWidth(), style = style)
        }
    }
}

/** Sends each `PatchNotApplied` of the app a second time. */
private class RefusalSentTwice(private val delegate: Connection) : Connection by delegate {
    override suspend fun send(frame: ByteArray) {
        delegate.send(frame = frame)
        if (isRefusal(frame = frame)) delegate.send(frame = frame)
    }

    private fun isRefusal(frame: ByteArray): Boolean = try {
        CODEC.decodeConsumerMessage(frame = frame) is ConsumerMessage.PatchNotApplied
    } catch (_: MessageDecodingException) {
        false
    }
}

private fun ProducerMessage.summary(): String = when (this) {
    is ProducerMessage.Screen -> "Screen $revision"
    is ProducerMessage.ScreenPatch -> "Patch $revision"
    else -> toString()
}
