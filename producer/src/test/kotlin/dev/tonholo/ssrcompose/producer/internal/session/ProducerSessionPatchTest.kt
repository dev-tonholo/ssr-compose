package dev.tonholo.ssrcompose.producer.internal.session

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.producer.ProducerLimits
import dev.tonholo.ssrcompose.producer.testing.ShownText
import dev.tonholo.ssrcompose.producer.testing.testDevice
import dev.tonholo.ssrcompose.producer.testing.texts
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.TimeSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

private const val SMALL_DOCUMENT_BYTES = 4_096
private const val FIRST_ROWS = 8
private const val MOST_UPDATES = 80
private const val STATE_WRITES = 10
private const val OTHER_REVISION_OFFSET = 99L

@OptIn(ExperimentalCoroutinesApi::class)
class ProducerSessionPatchTest {
    @Test
    fun `given a shown screen, when one text changes, then a patch from it is sent`() = runTest {
        // Arrange
        var counter by mutableIntStateOf(value = 0)
        val producer = patchProducer(HOME to { Counter(value = counter) })

        withClient(producer = producer) { client ->
            val first = client.open(screen = HOME)
            client.shown(revision = first.revision)

            // Act
            counter++
            advanceUntilIdle()
            val update = client.awaitReply()

            // Assert
            assertEquals(expected = first.revision, actual = assertIs<ProducerMessage.ScreenPatch>(value = update).base)
        }
    }

    @Test
    fun `given a declined patch, when the server changes, then the next patch starts from the shown revision`() =
        runTest {
            // Arrange
            var counter by mutableIntStateOf(value = 0)
            val producer = patchProducer(HOME to { Counter(value = counter) })

            withClient(producer = producer) { client ->
                val first = client.open(screen = HOME)
                client.shown(revision = first.revision)
                counter++
                advanceUntilIdle()
                val declined = assertIs<ProducerMessage.ScreenPatch>(value = client.awaitReply())
                client.send(message = ConsumerMessage.ScreenApplied(revision = declined.revision, shown = false))

                // Act
                counter++
                advanceUntilIdle()
                val next = assertIs<ProducerMessage.ScreenPatch>(value = client.awaitReply())

                // Assert
                assertEquals(expected = first.revision, actual = next.base)
            }
        }

    @Test
    fun `given a screen opened again, when it is sent, then it is whole`() {
        // Arrange
        val measurements = Measurements(
            perSecond = ProducerLimits().measurementsPerSecond,
            clock = TimeSource.Monotonic,
            deviceChanges = idleDeviceChanges(),
        )
        val outbox = ScreenOutbox(codec = CODEC, documentBytes = ProducerLimits().documentBytes, measurements = measurements)
        val document = screenOf(rows = textRows())
        outbox.encode(name = HOME, frame = newFrame(document = document, revision = BASE_REVISION))
        outbox.applied(screen = null, message = ConsumerMessage.ScreenApplied(revision = BASE_REVISION, shown = true))

        // Act
        outbox.openingScreen()
        val reopened = outbox.encode(name = HOME, frame = newFrame(document = document, revision = NEXT_REVISION))

        // Assert
        assertIs<EncodedScreen.Whole>(value = reopened)
    }

    @Test
    fun `given patches that add rows, when their bytes pass the size rule, then a whole screen is sent`() = runTest {
        // Arrange
        var rows by mutableIntStateOf(value = FIRST_ROWS)
        val producer = patchProducer(HOME to { Rows(count = rows) }, documentBytes = SMALL_DOCUMENT_BYTES)

        withClient(producer = producer) { client ->
            var revision = client.open(screen = HOME).revision

            // Act
            val updates = buildList {
                while (size < MOST_UPDATES && lastOrNull() !is ProducerMessage.Screen) {
                    client.shown(revision = revision)
                    rows++
                    advanceUntilIdle()
                    val update = client.awaitReply()
                    revision = update.revision()
                    add(element = update)
                }
            }

            // Assert
            assertIs<ProducerMessage.ScreenPatch>(value = updates.first())
            val whole = assertIs<ProducerMessage.Screen>(value = updates.last())
            assertEquals(expected = rows, actual = whole.content.root.texts().size)
        }
    }

    @Test
    fun `given a document over the limit reached by patches, when sent, then the screen is unavailable`() = runTest {
        // Arrange
        var rows by mutableIntStateOf(value = FIRST_ROWS)
        val producer = patchProducer(HOME to { Rows(count = rows) }, documentBytes = SMALL_DOCUMENT_BYTES)

        withClient(producer = producer) { client ->
            var revision = client.open(screen = HOME).revision

            // Act
            val updates = buildList {
                while (size < MOST_UPDATES && lastOrNull() !is ProducerMessage.ScreenUnavailable) {
                    client.shown(revision = revision)
                    rows++
                    advanceUntilIdle()
                    val update = client.awaitReply()
                    if (update !is ProducerMessage.ScreenUnavailable) revision = update.revision()
                    add(element = update)
                }
            }

            // Assert
            assertIs<ProducerMessage.ScreenPatch>(value = updates.first())
            assertUnavailable(actual = updates.last())
        }
    }

    @Test
    fun `given PatchNotApplied, when received, then the same revision is sent whole, and once`() = runTest {
        // Arrange
        var counter by mutableIntStateOf(value = 0)
        val producer = patchProducer(HOME to { Counter(value = counter) })

        withClient(producer = producer) { client ->
            val patch = patchAfter(client = client) { counter++ }

            // Act
            client.refused(revision = patch.revision)
            advanceUntilIdle()
            val whole = assertIs<ProducerMessage.Screen>(value = client.awaitReply())
            client.refused(revision = patch.revision)
            advanceUntilIdle()

            // Assert
            assertEquals(expected = patch.revision, actual = whole.revision)
            assertEquals(expected = listOf("1"), actual = whole.content.root.texts())
            client.expectNoReply()
            client.shown(revision = whole.revision)
            counter++
            advanceUntilIdle()
            val next = assertIs<ProducerMessage.ScreenPatch>(value = client.awaitReply())
            assertEquals(expected = whole.revision, actual = next.base)
        }
    }

    @Test
    fun `given a patch that is still leaving, when PatchNotApplied names it, then the whole screen follows it`() =
        runTest {
            // Arrange
            var counter by mutableIntStateOf(value = 0)
            val producer = patchProducer(HOME to { Counter(value = counter) })
            val held = HeldPatch()

            withClient(producer = producer, wrapServer = held::wrap) { client ->
                val first = client.open(screen = HOME)
                client.shown(revision = first.revision)
                counter++
                advanceUntilIdle()

                // Act
                client.refused(revision = first.revision + 1)
                advanceUntilIdle()
                client.expectNoReply()
                held.release()
                advanceUntilIdle()

                // Assert
                val patch = assertIs<ProducerMessage.ScreenPatch>(value = client.awaitReply())
                val whole = assertIs<ProducerMessage.Screen>(value = client.awaitReply())
                assertEquals(expected = patch.revision, actual = whole.revision)
            }
        }

    @Test
    fun `given PatchNotApplied and then shown for a patch that is still leaving, when it left, then a whole screen follows`() =
        runTest {
            // Arrange
            var counter by mutableIntStateOf(value = 0)
            val producer = patchProducer(HOME to { Counter(value = counter) })
            val held = HeldPatch()

            withClient(producer = producer, wrapServer = held::wrap) { client ->
                val first = client.open(screen = HOME)
                client.shown(revision = first.revision)
                counter++
                advanceUntilIdle()
                client.refused(revision = first.revision + 1)
                client.shown(revision = first.revision + 1)
                advanceUntilIdle()

                // Act
                held.release()
                advanceUntilIdle()

                // Assert
                assertIs<ProducerMessage.ScreenPatch>(value = client.awaitReply())
                assertIs<ProducerMessage.Screen>(value = client.awaitReply())
            }
        }

    @Test
    fun `given a whole screen that waits for the connection, when OpenScreen arrives, then only the new screen is sent`() =
        runTest {
            // Arrange
            var counter by mutableIntStateOf(value = 0)
            val producer = patchProducer(
                HOME to { Counter(value = counter) },
                DETAILS to { ShownText(text = DETAILS) },
            )
            val held = HeldPatch()

            withClient(producer = producer, wrapServer = held::wrap) { client ->
                val first = client.open(screen = HOME)
                client.shown(revision = first.revision)
                counter++
                advanceUntilIdle()
                client.refused(revision = first.revision + 1)

                // Act
                client.request(screen = DETAILS)
                advanceUntilIdle()
                held.release()
                advanceUntilIdle()

                // Assert
                assertIs<ProducerMessage.ScreenPatch>(value = client.awaitReply())
                val whole = assertIs<ProducerMessage.Screen>(value = client.awaitReply())
                assertEquals(expected = DETAILS, actual = whole.screen)
                client.expectNoReply()
            }
        }

    @Test
    fun `given PatchNotApplied for a whole screen or another revision, when received, then nothing is sent`() =
        runTest {
            // Arrange
            var counter by mutableIntStateOf(value = 0)
            val producer = patchProducer(HOME to { Counter(value = counter) })

            withClient(producer = producer) { client ->
                val first = client.open(screen = HOME)

                // Act
                client.refused(revision = first.revision)
                advanceUntilIdle()
                client.expectNoReply()
                client.shown(revision = first.revision)
                counter++
                advanceUntilIdle()
                val patch = assertIs<ProducerMessage.ScreenPatch>(value = client.awaitReply())
                client.refused(revision = patch.revision + OTHER_REVISION_OFFSET)
                advanceUntilIdle()

                // Assert
                client.expectNoReply()
                client.refused(revision = patch.revision)
                assertEquals(expected = patch.revision, actual = client.awaitReply().revision())
            }
        }

    @Test
    fun `given a patch that waits for its answer, when the server changes ten times, then the screen is not rendered until the answer`() =
        runTest {
            // Arrange
            var counter by mutableIntStateOf(value = 0)
            val rendered = mutableListOf<Int>()
            val producer = patchProducer(
                HOME to {
                    val value = counter
                    SideEffect { rendered.add(element = value) }
                    Counter(value = value)
                },
            )

            withClient(producer = producer) { client ->
                val first = client.open(screen = HOME)
                client.shown(revision = first.revision)
                counter++
                advanceUntilIdle()
                val waiting = assertIs<ProducerMessage.ScreenPatch>(value = client.awaitReply())
                val renderedBefore = rendered.toList()

                // Act
                repeat(times = STATE_WRITES) {
                    counter++
                    advanceUntilIdle()
                }
                val renderedWhileWaiting = rendered.toList()
                client.shown(revision = waiting.revision)
                advanceUntilIdle()
                val next = client.awaitReply()
                advanceUntilIdle()

                // Assert
                assertEquals(expected = renderedBefore, actual = renderedWhileWaiting)
                assertEquals(expected = renderedBefore + counter, actual = rendered)
                val patch = assertIs<ProducerMessage.ScreenPatch>(value = next)
                val text = assertIs<DocumentNode.Text>(value = patch.content.nodes.single())
                assertEquals(expected = "$counter", actual = text.text)
                client.expectNoReply()
            }
        }
}

private fun idleDeviceChanges(): DeviceChanges = DeviceChanges(
    initial = testDevice(),
    events = MutableSharedFlow(),
    budget = TriggerBudget(perSecond = ProducerLimits().callbacksPerSecond, timeSource = TimeSource.Monotonic),
)

private fun TestScope.patchProducer(
    vararg screens: Pair<String, @Composable () -> Unit>,
    documentBytes: Int = ProducerLimits().documentBytes,
) = screenProducer(
    screens = screens,
    limits = ProducerLimits(documentBytes = documentBytes, sceneTaskLimit = UNWATCHED_SCENE_TASKS),
    environment = screenEnvironment(virtualScene = true),
)

@Composable
private fun Counter(value: Int) {
    ShownText(text = "$value")
}

@Composable
private fun Rows(count: Int) {
    Column {
        repeat(times = count) { row -> ShownText(text = "Row $row") }
    }
}

private suspend fun ScreenClient.shown(revision: Long) =
    send(message = ConsumerMessage.ScreenApplied(revision = revision, shown = true))

private suspend fun ScreenClient.refused(revision: Long) =
    send(message = ConsumerMessage.PatchNotApplied(revision = revision))

/** Opens the home screen, shows it, and gives the patch that [change] leads to. */
@OptIn(ExperimentalCoroutinesApi::class)
private suspend fun TestScope.patchAfter(client: ScreenClient, change: () -> Unit): ProducerMessage.ScreenPatch {
    client.shown(revision = client.open(screen = HOME).revision)
    change()
    advanceUntilIdle()
    return assertIs<ProducerMessage.ScreenPatch>(value = client.awaitReply())
}

/** Keeps the first patch from leaving until [release]. */
private class HeldPatch {
    private val released = CompletableDeferred<Unit>()

    fun wrap(server: Connection): Connection = object : Connection by server {
        override suspend fun send(frame: ByteArray) {
            if (CODEC.decodeProducerMessage(frame = frame) is ProducerMessage.ScreenPatch) released.await()
            server.send(frame = frame)
        }
    }

    fun release() {
        released.complete(value = Unit)
    }
}

private fun ProducerMessage.revision(): Long = when (this) {
    is ProducerMessage.Screen -> revision
    is ProducerMessage.ScreenPatch -> revision
    else -> error(message = "Not a document: $this")
}
