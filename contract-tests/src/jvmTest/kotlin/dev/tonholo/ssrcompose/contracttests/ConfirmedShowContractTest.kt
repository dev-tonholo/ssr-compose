package dev.tonholo.ssrcompose.contracttests

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import dev.tonholo.ssrcompose.consumer.internal.session.SessionState
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import dev.tonholo.ssrcompose.producer.LocalConsumer
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val GREETING = "Greeting"
private const val TICK_PARAM = "tick"
private const val TEXT_SP = 14
private const val MEASURED_WIDTH_DP = 120f
private const val MEASURED_HEIGHT_DP = 40f

@OptIn(ExperimentalCoroutinesApi::class)
class ConfirmedShowContractTest {
    @Test
    fun `given a home tick with unchanged size, when confirmed, then producer sends one Screen`() =
        runTest {
            // Arrange
            var ticks by mutableIntStateOf(value = 0)
            val producer = producer {
                ScaledBasicText(
                    text = "Tick $ticks",
                    style = TextStyle(fontFamily = LocalConsumer.current.fonts.default, fontSize = TEXT_SP.sp),
                )
                ConsumerComponent(
                    catalogVersion = CatalogVersion(value = CATALOG),
                    name = GREETING,
                    values = mapOf(TICK_PARAM to DataValue.Text(value = ticks.toString())),
                )
            }
            lateinit var recording: RecordingConnection
            withSession(
                producer = producer,
                clock = testScheduler.timeSource,
                serverSide = { connection -> RecordingConnection(delegate = connection).also { recording = it } },
            ) { session ->
                val initial = session.awaitPending()
                val componentId = initial.document.root.componentId()
                val measurement = Measurement(
                    id = componentId,
                    width = MEASURED_WIDTH_DP,
                    height = MEASURED_HEIGHT_DP,
                )
                session.reportMeasurements(revision = initial.revision, components = listOf(measurement))
                session.reportHandled(revision = initial.revision, shown = false)
                val shown = session.awaitShown()
                session.reportHandled(revision = shown.revision, shown = true)
                runCurrent()

                // Act
                ticks++
                val tickPending = session.pendingDocument.filterNotNull().first { it.revision > shown.revision }
                session.reportMeasurements(revision = tickPending.revision, components = listOf(measurement))
                session.confirmPending(revision = tickPending.revision)
                session.reportHandled(revision = tickPending.revision, shown = true)
                recording.awaitRecorded(exchange = Exchange.AppliedReceived(revision = tickPending.revision))

                // Assert
                val current = assertIs<SessionState.Showing>(value = session.state.value)
                assertEquals(expected = tickPending.revision, actual = current.revision)
                assertNull(actual = session.pendingDocument.value)
                assertTrue(actual = current.applied.componentsById.getValue(key = componentId).measured)
                val tickExchanges = recording.exchanges.filter { exchange -> exchange.revision >= tickPending.revision }
                assertEquals(
                    expected = listOf(
                        Exchange.ScreenSent(revision = tickPending.revision),
                        Exchange.MeasuredReceived(revision = tickPending.revision),
                        Exchange.AppliedReceived(revision = tickPending.revision),
                    ),
                    actual = tickExchanges,
                )
            }
        }
}

private fun DocumentNode.Box.componentId(): Int = children.filterIsInstance<DocumentNode.Component>().single().id
