package dev.tonholo.ssrcompose.contracttests

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import dev.tonholo.ssrcompose.producer.LocalConsumer
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

private const val GREETING = "Greeting"
private const val MEASURED_WIDTH_DP = 120f
private const val MEASURED_HEIGHT_DP = 40f
private const val TEXT_SP = 14
private const val FRAMES_TO_HANDLE = 5
private const val INITIAL_REVISION = 0L
private const val FRAMES_WAITING_AT_MOST = 1
private val SLOW_FRAME_CLOCK = 100.milliseconds
private val PRODUCER_TICK = 1.milliseconds
private val REPORT_SPACING_ELAPSED = 100.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class UpdateWindowContractTest {
    @Test
    fun `given a producer that changes faster than a slow frame clock, when frames flow, then two never wait`() =
        runTest {
            // Arrange
            var ticks by mutableIntStateOf(value = 0)
            val producer = producer { TickText(ticks = ticks) }
            lateinit var recording: RecordingConnection
            withSession(
                producer = producer,
                serverSide = { connection -> RecordingConnection(delegate = connection).also { recording = it } },
            ) { session ->
                val ticker = launch(context = Dispatchers.Default) {
                    while (isActive) {
                        ticks++
                        delay(duration = PRODUCER_TICK)
                    }
                }

                // Act
                var handled = INITIAL_REVISION
                repeat(times = FRAMES_TO_HANDLE) {
                    val frame = session.awaitShownAfter(revision = handled)
                    awaitSlowFrameClock()
                    session.reportHandled(revision = frame.revision, shown = true)
                    handled = frame.revision
                }
                ticker.cancel()

                // Assert
                assertTrue(actual = recording.exchanges.mostFramesWaiting() <= FRAMES_WAITING_AT_MOST)
                assertTrue(actual = recording.exchanges.count { it is Exchange.ScreenSent } >= FRAMES_TO_HANDLE)
            }
        }

    @Test
    fun `given a report held on a shown frame, when it is handled, then the acknowledgement follows the report`() =
        runTest {
            // Arrange
            var ticks by mutableIntStateOf(value = 0)
            val producer = producer {
                TickText(ticks = ticks)
                ConsumerComponent(catalogVersion = CatalogVersion(value = CATALOG), name = GREETING)
            }
            lateinit var recording: RecordingConnection
            withSession(
                producer = producer,
                clock = testScheduler.timeSource,
                serverSide = { connection -> RecordingConnection(delegate = connection).also { recording = it } },
            ) { session ->
                val pending = session.awaitPending()
                val measurement = Measurement(
                    id = pending.document.root.componentId(),
                    width = MEASURED_WIDTH_DP,
                    height = MEASURED_HEIGHT_DP,
                )
                session.reportMeasurements(revision = pending.revision, components = listOf(measurement))
                session.reportHandled(revision = pending.revision, shown = false)
                val shown = session.awaitShown()

                // Act
                ticks++
                awaitSlowFrameClock()
                delay(duration = REPORT_SPACING_ELAPSED)
                session.reportMeasurements(revision = shown.revision, components = listOf(measurement))
                runCurrent()
                session.reportMeasurements(revision = shown.revision, components = listOf(measurement))
                session.reportHandled(revision = shown.revision, shown = true)
                val next = session.awaitShownAfter(revision = shown.revision)

                // Assert
                val exchanges = recording.exchanges
                assertEquals(
                    expected = listOf(
                        Exchange.ScreenSent(revision = shown.revision),
                        Exchange.MeasuredReceived(revision = shown.revision),
                        Exchange.MeasuredReceived(revision = shown.revision),
                        Exchange.AppliedReceived(revision = shown.revision),
                    ),
                    actual = exchanges.filter { exchange -> exchange.revision == shown.revision },
                )
                val acknowledgedAt = exchanges.indexOf(element = Exchange.AppliedReceived(revision = shown.revision))
                val nextSentAt = exchanges.indexOf(element = Exchange.ScreenSent(revision = next.revision))
                assertTrue(actual = nextSentAt > acknowledgedAt)
            }
        }
}

private suspend fun awaitSlowFrameClock() = withContext(context = Dispatchers.Default) {
    delay(duration = SLOW_FRAME_CLOCK)
}

private fun DocumentNode.Box.componentId(): Int = children.filterIsInstance<DocumentNode.Component>().single().id

private fun List<Exchange>.mostFramesWaiting(): Int {
    val waiting = mutableSetOf<Long>()
    var most = 0
    forEach { exchange ->
        when (exchange) {
            is Exchange.ScreenSent -> waiting.add(element = exchange.revision)
            is Exchange.AppliedReceived -> waiting.removeAll { revision -> revision <= exchange.revision }
            is Exchange.MeasuredReceived -> Unit
        }
        most = maxOf(most, waiting.size)
    }
    return most
}

@Composable
private fun TickText(ticks: Int) {
    ScaledBasicText(
        text = "$ticks",
        style = TextStyle(fontFamily = LocalConsumer.current.fonts.default, fontSize = TEXT_SP.sp),
    )
}
