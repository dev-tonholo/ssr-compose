package dev.tonholo.ssrcompose.contracttests

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import dev.tonholo.ssrcompose.consumer.internal.session.switched
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.producer.LocalSwitcher
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest

private const val ROWS = 8

@OptIn(ExperimentalCoroutinesApi::class)
class SwitcherContractTest {
    @Test
    fun `given a tapped switcher, when the server changes a text in that variant, then it arrives as a patch`() =
        runTest {
            // Arrange
            var label by mutableIntStateOf(value = 0)
            val producer = producer {
                Column {
                    LocalSwitcher(variants = 2) { variant ->
                        if (variant == 0) ServerText(text = "Alpha") else ServerText(text = "Beta $label")
                    }
                    repeat(times = ROWS) { row -> ServerText(text = "Row $row") }
                }
            }
            lateinit var recording: RecordingConnection
            withSession(
                producer = producer,
                clock = testScheduler.timeSource,
                serverSide = { connection -> RecordingConnection(delegate = connection).also { recording = it } },
            ) { session ->
                val first = session.awaitShown()
                val switcher = first.document.root.children.filterIsInstance<DocumentNode.Switcher>().single()
                session.reportHandled(revision = first.revision, shown = true)
                recording.awaitRecorded(exchange = Exchange.AppliedReceived(revision = first.revision))

                // Act
                session.switches.choices.choose(switcher = switcher.id, variant = 1)
                session.switched(switcher = switcher.id, variant = 1)
                val switched = session.awaitShownAfter(revision = first.revision)
                session.reportHandled(revision = switched.revision, shown = true)
                recording.awaitRecorded(exchange = Exchange.AppliedReceived(revision = switched.revision))
                label++
                val updated = session.awaitShownAfter(revision = switched.revision)

                // Assert
                val patch = assertIs<ProducerMessage.ScreenPatch>(value = recording.messages().last())
                assertEquals(expected = switched.revision, actual = patch.base)
                assertEquals(expected = 1, actual = session.switches.choices.variantOf(node = switcher))
                val updatedSwitcher = updated.document.root.children.filterIsInstance<DocumentNode.Switcher>().single()
                assertEquals(expected = 1, actual = updatedSwitcher.selected)
                assertContains(
                    iterable = updatedSwitcher.variants[1].filterIsInstance<DocumentNode.Text>().map { it.text },
                    element = "Beta 1",
                )
            }
        }
}
