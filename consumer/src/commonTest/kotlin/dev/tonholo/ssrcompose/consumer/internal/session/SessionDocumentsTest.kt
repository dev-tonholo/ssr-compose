@file:OptIn(ExperimentalCoroutinesApi::class)

package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.pendingFrame
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val REVISION = 4L
private val MEASUREMENT = Measurement(id = COMPONENT_ID, width = 100f, height = 40f)

class SessionDocumentsTest {
    @Test
    fun `given a collector that resumes at once, when it confirms a held document, then its report stays queued`() =
        runTest {
            // Arrange
            val documents = SessionDocuments(clock = testScheduler.timeSource)
            val sent = mutableListOf<ConsumerMessage>()
            backgroundScope.launch(context = UnconfinedTestDispatcher(scheduler = testScheduler)) {
                documents.pending.filterNotNull().collect { pending ->
                    documents.report(revision = pending.revision, components = listOf(MEASUREMENT))
                    documents.confirm(revision = pending.revision)
                }
            }

            // Act
            documents.holdAside(document = askingDocument())
            backgroundScope.launch { documents.sendReports { message -> sent += message } }
            runCurrent()

            // Assert
            val shown = assertIs<SessionState.Showing>(value = documents.state.value)
            assertEquals(expected = REVISION, actual = shown.revision)
            assertEquals(
                expected = listOf<ConsumerMessage>(
                    ConsumerMessage.ComponentMeasured(revision = REVISION, components = listOf(MEASUREMENT)),
                ),
                actual = sent,
            )
        }
}

private fun askingDocument() = pendingFrame(
    document = documentOf(componentNode(id = COMPONENT_ID, name = COMPONENT).copy(measured = false)),
    revision = REVISION,
)
