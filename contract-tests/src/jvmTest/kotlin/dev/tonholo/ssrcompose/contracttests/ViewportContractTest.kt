package dev.tonholo.ssrcompose.contracttests

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.document.Viewport
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageCodec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest

private val RESIZED = Viewport(width = 300f, height = 500f)

class ViewportContractTest {
    @Test
    fun `given a shown screen, when the app sends a new viewport, then it has the new size and its state`() = runTest {
        // Arrange
        var createdStates = 0
        val producer = producer {
            remember { ++createdStates }
            Box(modifier = Modifier.fillMaxSize())
        }
        lateinit var appConnection: Connection
        withSession(
            producer = producer,
            clientSide = { connection -> connection.also { appConnection = it } },
        ) { session ->
            val first = session.awaitShown()
            session.reportHandled(revision = first.revision, shown = true)

            // Act
            val message = ConsumerMessage.ViewportChanged(viewport = RESIZED)
            appConnection.send(frame = MessageCodec.json().encode(message = message))
            val resized = session.awaitShownAfter(revision = first.revision)

            // Assert
            val root = resized.document.root
            assertEquals(expected = RESIZED, actual = Viewport(width = root.width, height = root.height))
            assertEquals(expected = 1, actual = createdStates)
        }
    }

    @Test
    fun `given a counter on an open screen, when its room shrinks, then the next document keeps the count`() = runTest {
        // Arrange
        var createdStates = 0
        val producer = producer {
            remember { ++createdStates }
            Box(modifier = Modifier.fillMaxSize())
        }
        val space = FakeScreenSpace()
        withSession(producer = producer, screenSpace = space) { session ->
            val first = session.awaitShown()
            session.reportHandled(revision = first.revision, shown = true)

            // Act
            space.room = RESIZED
            Snapshot.sendApplyNotifications()
            val resized = session.awaitShownAfter(revision = first.revision)

            // Assert
            val root = resized.document.root
            assertEquals(expected = RESIZED, actual = Viewport(width = root.width, height = root.height))
            assertEquals(expected = 1, actual = createdStates)
        }
    }
}
