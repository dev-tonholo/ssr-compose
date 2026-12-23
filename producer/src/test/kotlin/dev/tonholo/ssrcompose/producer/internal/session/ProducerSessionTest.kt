package dev.tonholo.ssrcompose.producer.internal.session

import app.cash.turbine.test
import app.cash.turbine.testIn
import app.cash.turbine.turbineScope
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.Viewport
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.handshake.Answer
import dev.tonholo.ssrcompose.core.handshake.AppIdentity
import dev.tonholo.ssrcompose.core.handshake.ContractVersion
import dev.tonholo.ssrcompose.core.handshake.Introduction
import dev.tonholo.ssrcompose.core.handshake.RefusalKind
import dev.tonholo.ssrcompose.core.message.ActionId
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.core.testing.InMemoryConnection
import dev.tonholo.ssrcompose.producer.DefaultProducer
import dev.tonholo.ssrcompose.producer.Producer
import dev.tonholo.ssrcompose.producer.ProducerEvent
import dev.tonholo.ssrcompose.producer.ProducerLimits
import dev.tonholo.ssrcompose.producer.internal.ProducerEnvironment
import dev.tonholo.ssrcompose.producer.internal.admission.ProducerCodecs
import dev.tonholo.ssrcompose.producer.internal.registry.Registration
import dev.tonholo.ssrcompose.producer.internal.registry.ScreenRegistry
import dev.tonholo.ssrcompose.producer.testing.fakeServerTextLayout
import dev.tonholo.ssrcompose.producer.testing.testDevice
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout

private const val CONTRACT_VERSION_BYTES = 4
private const val TEST_TIMEOUT_MILLIS = 1_000L
private const val VIEWPORT_SIDE = 100f
private const val HOME_SCREEN = "home"
private const val UNKNOWN_SCREEN = "unknown"
private const val OVERSIZED_MEASUREMENT_COUNT = 10_001

/** The CBOR breaks that end the measurement list, the message and the wrapper that names its type. */
private const val CLOSING_BREAKS = 3

class ProducerSessionTest {
    private val servedCatalog = CatalogVersion(value = "1")
    private val unservedCatalog = CatalogVersion(value = "2")
    private val contractOne = ContractVersion(value = 1)
    private val contractTwo = ContractVersion(value = 2)

    @Test
    fun `given valid introduction, when served, then Accepted 1 is sent first`() = runTest {
        // Arrange
        [val server, val client] = InMemoryConnection.pair()
        val producer = createProducer()
        val introduction = createIntroduction()
        val serveJob = launch { producer.serve(connection = server) }

        // Act
        client.send(frame = CODEC.encodeFirstFrame(introduce = ConsumerMessage.Introduce(introduction = introduction)))
        val reply = CODEC.decodeProducerMessage(frame = client.awaitReply())
        client.close()
        serveJob.join()

        // Assert
        assertEquals(
            expected = ProducerMessage.Answered(answer = Answer.Accepted(contractVersion = contractOne)),
            actual = reply,
        )
    }

    @Test
    fun `given invalid first frame, when served, then sends IntroductionNotValid and returns`() =
        runTest {
            // Arrange
            val producer = createProducer()
            // Act
            val reply = producer.replyTo(frame = byteArrayOf(0, 1))

            // Assert
            assertRefusal(
                kind = RefusalKind.IntroductionNotValid,
                reason = "The server could not read this app's request. Please try again.",
                reply = reply,
            )
        }

    @Test
    fun `given a first frame in JSON, when a producer gets it, then it refuses the introduction as not valid`() =
        runTest {
            // Arrange
            val producer = createProducer()
            val introduce = ConsumerMessage.Introduce(introduction = createIntroduction())
            [val server, val client] = InMemoryConnection.pair()
            val serveJob = launch { server.use { producer.serve(connection = it) } }

            // Act
            client.send(frame = MessageCodec.json().encodeFirstFrame(introduce = introduce))
            val reply = CODEC.decodeProducerMessage(frame = client.awaitReply())
            client.close()
            serveJob.join()

            // Assert
            assertRefusal(
                kind = RefusalKind.IntroductionNotValid,
                reason = "The server could not read this app's request. Please try again.",
                reply = reply,
            )
        }

    @Test
    fun `given contract version too old, when served, then sends ContractVersionTooOld and returns`() =
        runTest {
            // Arrange
            val producer = createProducer()
            val oldFrame = prefixFrame(version = ContractVersion(value = 0), payload = byteArrayOf())
            // Act
            val reply = producer.replyTo(frame = oldFrame)

            // Assert
            assertRefusal(
                kind = RefusalKind.ContractVersionTooOld,
                reason = "This app is too old for the server. Please update the app.",
                reply = reply,
            )
        }

    @Test
    fun `given contract version too new, when served, then sends ContractVersionTooNew and returns`() =
        runTest {
            // Arrange
            val producer = createProducer()
            val newFrame = prefixFrame(version = contractTwo, payload = byteArrayOf())
            // Act
            val reply = producer.replyTo(frame = newFrame)

            // Assert
            assertRefusal(
                kind = RefusalKind.ContractVersionTooNew,
                reason = "This app is newer than the server. Please try again later.",
                reply = reply,
            )
        }

    @Test
    fun `given unheld font version, when served, then sends FontVersionNotSupported and returns`() =
        runTest {
            // Arrange
            val producer = createProducer()
            val introduction = createIntroduction(fontVersion = FontBundleVersion(value = "v1"))
            // Act
            val reply = producer.replyToIntroduction(introduction = introduction)

            // Assert
            assertRefusal(
                kind = RefusalKind.FontVersionNotSupported,
                reason = "This version of the app is no longer supported. Please update the app.",
                reply = reply,
            )
        }

    @Test
    fun `given connection closed before first frame, when served, then returns without closing`() = runTest {
        // Arrange
        val connection = FakeConnection(incoming = emptyFlow())
        val producer = createProducer()

        // Act
        producer.serve(connection = connection)

        // Assert
        assertEquals(expected = 0, actual = connection.closeCalls)
        assertTrue(actual = connection.sentFrames.isEmpty())
    }

    @Test
    fun `given accepted session, when app closes, then serve returns`() = runTest {
        // Arrange
        [val server, val client] = InMemoryConnection.pair()
        val producer = createProducer()
        val introduction = createIntroduction()
        val serveJob = launch { producer.serve(connection = server) }
        client.send(frame = CODEC.encodeFirstFrame(introduce = ConsumerMessage.Introduce(introduction = introduction)))
        client.awaitReply()

        // Act
        client.close()
        serveJob.join()

        // Assert
    }

    @Test
    fun `given suspended input, when serve is cancelled, then cancellation propagates`() = runTest {
        // Arrange
        val connection = FakeConnection(incoming = flow { awaitCancellation() })
        val producer = createProducer()
        // Act
        var serveReturned = false
        assertFailsWith<TimeoutCancellationException> {
            withTimeout(timeMillis = TEST_TIMEOUT_MILLIS) {
                producer.serve(connection = connection)
                serveReturned = true
            }
        }

        // Assert
        assertFalse(actual = serveReturned)
        assertEquals(expected = 0, actual = connection.closeCalls)
    }

    @Test
    fun `given a bad frame after acceptance, when served, then decodes the next message`() = runTest {
        // Arrange
        val codec = FakeCodec(codec = CODEC)
        val validMessage = ConsumerMessage.DeviceChanged(device = testDevice())
        val connection = FakeConnection(
            incoming = flowOf(
                CODEC.encodeFirstFrame(introduce = ConsumerMessage.Introduce(introduction = createIntroduction())),
                "not-a-message".encodeToByteArray(),
                CODEC.encode(message = validMessage),
            ),
        )
        val producer = createProducer(codecs = mapOf(codec.contractVersion to codec))
        // Act
        producer.serve(connection = connection)

        // Assert
        assertEquals(expected = listOf<ConsumerMessage>(validMessage), actual = codec.decodedMessages)
    }

    @Test
    fun `given an open screen, when a frame is unreadable, then reports it and can reopen`() = runTest {
        // Arrange
        val producer = createProducer()
        [val server, val client] = InMemoryConnection.pair()
        val serveJob = launch { producer.serve(connection = server) }
        client.acceptSession()
        val first = client.openHome()

        producer.events.test {
            // Act
            client.send(frame = "not-a-message".encodeToByteArray())
            val next = client.openHome()

            // Assert
            assertMessageRefused(event = awaitItem(), screen = HOME_SCREEN)
            assertTrue(actual = next.revision > first.revision)
        }
        client.close()
        serveJob.join()
    }

    @Test
    fun `given a full report budget, when another frame is unreadable, then only its report is dropped`() = runTest {
        // Arrange
        val limit = 2
        val producer = createProducer(limits = ProducerLimits(callbacksPerSecond = limit))
        [val server, val client] = InMemoryConnection.pair()
        val serveJob = launch { producer.serve(connection = server) }
        client.acceptSession()

        producer.events.test {
            // Act
            repeat(limit) {
                client.send(frame = "not-a-message".encodeToByteArray())
                assertMessageRefused(event = awaitItem(), screen = null)
            }
            client.send(frame = "not-a-message".encodeToByteArray())
            client.requestScreen(screen = UNKNOWN_SCREEN)

            // Assert
            assertEquals(
                expected = ProducerEvent.ScreenNotRegistered(screen = UNKNOWN_SCREEN, catalogVersion = servedCatalog),
                actual = awaitItem(),
            )
            expectNoEvents()
        }
        client.close()
        serveJob.join()
    }

    @Test
    fun `given 10001 measurements, when the frame arrives, then reports refusal and keeps serving`() = runTest {
        // Arrange
        val producer = createProducer()
        [val server, val client] = InMemoryConnection.pair()
        val serveJob = launch { producer.serve(connection = server) }
        client.acceptSession()
        val frame = measurementsFrame(count = OVERSIZED_MEASUREMENT_COUNT)

        producer.events.test {
            // Act
            client.send(frame = frame)
            client.requestScreen(screen = UNKNOWN_SCREEN)

            // Assert
            assertMessageRefused(event = awaitItem(), screen = null)
            assertIs<ProducerMessage.ScreenUnavailable>(value = CODEC.decodeProducerMessage(frame = client.awaitReply()))
            cancelAndIgnoreRemainingEvents()
        }
        client.close()
        serveJob.join()
    }

    @Test
    fun `given blocked acceptance, when input ends after another frame, then serve returns`() = runTest {
        // Arrange
        val sending = CompletableDeferred<Unit>()
        val connection = FakeConnection(
            incoming = flow {
                emit(CODEC.encodeFirstFrame(introduce = ConsumerMessage.Introduce(introduction = createIntroduction())))
                sending.await()
                emit(CODEC.encode(message = ConsumerMessage.DeviceChanged(device = testDevice())))
            },
            onSend = {
                sending.complete(Unit)
                awaitCancellation()
            },
        )
        val producer = createProducer()
        // Act
        withTimeout(timeMillis = TEST_TIMEOUT_MILLIS) { producer.serve(connection = connection) }

        // Assert
        assertEquals(expected = 0, actual = connection.closeCalls)
    }

    @Test
    fun `given send fails, when served, then the transport failure propagates`() = runTest {
        // Arrange
        val failure = IllegalStateException("send failed")
        val connection = FakeConnection(incoming = flowOf(byteArrayOf()), onSend = { throw failure })
        val producer = createProducer()
        // Act
        val thrown = assertFailsWith<IllegalStateException> { producer.serve(connection = connection) }

        // Assert
        assertEquals(expected = failure.message, actual = thrown.message)
        assertEquals(expected = 0, actual = connection.closeCalls)
    }

    @Test
    fun `given incoming fails, when served, then the transport failure propagates`() = runTest {
        // Arrange
        val failure = IllegalStateException("incoming failed")
        val connection = FakeConnection(incoming = flow { throw failure })
        val producer = createProducer()
        // Act
        val thrown = assertFailsWith<IllegalStateException> { producer.serve(connection = connection) }

        // Assert
        assertEquals(expected = failure.message, actual = thrown.message)
        assertEquals(expected = 0, actual = connection.closeCalls)
    }

    @Test
    fun `given serve cancelled before session dispatcher runs, when cancelled, then leaves connection open`() = runTest {
        // Arrange
        val unscheduledDispatcher = StandardTestDispatcher(scheduler = testScheduler, name = "session")
        val connection = FakeConnection(incoming = flow { awaitCancellation() })
        val producer = createProducer(sessionContext = unscheduledDispatcher)
        val serveJob = launch(start = CoroutineStart.UNDISPATCHED) {
            producer.serve(connection = connection)
        }

        // Act
        serveJob.cancelAndJoin()

        // Assert
        assertEquals(expected = 0, actual = connection.closeCalls)
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun `given messages after acceptance, when served, then ignores them and sends nothing`() = runTest {
        // Arrange
        [val server, val client] = InMemoryConnection.pair()
        val producer = createProducer()
        val introduction = createIntroduction()
        val serveJob = launch { producer.serve(connection = server) }
        client.send(frame = CODEC.encodeFirstFrame(introduce = ConsumerMessage.Introduce(introduction = introduction)))
        client.awaitReply()

        // Act
        val messages = listOf(
            ConsumerMessage.Trigger(action = ActionId(value = "a1"), arguments = emptyList()),
            ConsumerMessage.DeviceChanged(device = testDevice()),
            ConsumerMessage.Switched(switcher = 1, variant = 0),
            ConsumerMessage.ScreenApplied(revision = 1L, shown = true),
            ConsumerMessage.ComponentMeasured(
                revision = 1L,
                components = listOf(Measurement(id = 1, width = 10f, height = 10f)),
            ),
        )
        for (message in messages) {
            client.send(frame = CODEC.encode(message = message))
        }
        runCurrent()
        client.incoming.test { expectNoEvents() }

        // Assert
        assertTrue(actual = serveJob.isActive)

        client.close()
        serveJob.join()
    }

    @Test
    fun `given unsupported catalog, when refused, then replies and emits its kind and introduction`() = runTest {
        // Arrange
        val producer = createProducer()
        val introduction = createIntroduction(catalogVersion = unservedCatalog)

        producer.events.test {
            // Act
            val reply = producer.replyToIntroduction(introduction = introduction)

            // Assert
            assertRefusal(
                kind = RefusalKind.CatalogVersionNotSupported,
                reason = "This version of the app is no longer supported. Please update the app.",
                reply = reply,
            )
            assertEquals(
                expected = ProducerEvent.Refused(kind = RefusalKind.CatalogVersionNotSupported, introduction = introduction),
                actual = awaitItem(),
            )
        }
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun `given unsupported catalog, when served, then emits refusal before sending reply`() = runTest {
        // Arrange
        val producer = createProducer()
        val introduction = createIntroduction(catalogVersion = unservedCatalog)
        val refusedEvent = CompletableDeferred<ProducerEvent>()
        val eventJob = launch(context = UnconfinedTestDispatcher(scheduler = testScheduler), start = CoroutineStart.UNDISPATCHED) {
            producer.events.collect { refusedEvent.complete(it) }
        }
        val expected = ProducerEvent.Refused(kind = RefusalKind.CatalogVersionNotSupported, introduction = introduction)
        val connection = FakeConnection(
            incoming = flowOf(CODEC.encodeFirstFrame(introduce = ConsumerMessage.Introduce(introduction = introduction))),
            onSend = {
                assertTrue(actual = refusedEvent.isCompleted)
                assertEquals(expected = expected, actual = refusedEvent.await())
            },
        )

        // Act
        producer.serve(connection = connection)

        // Assert
        eventJob.cancel()
    }

    @Test
    fun `given accepted introduction and failed send, when served, then transport failure propagates`() = runTest {
        // Arrange
        val failure = IllegalStateException("send failed")
        val connection = FakeConnection(
            incoming = flowOf(
                CODEC.encodeFirstFrame(
                    introduce = ConsumerMessage.Introduce(introduction = createIntroduction()),
                ),
            ),
            onSend = { throw failure },
        )
        val producer = createProducer()

        // Act
        val thrown = assertFailsWith<IllegalStateException> { producer.serve(connection = connection) }

        // Assert
        assertEquals(expected = failure.message, actual = thrown.message)
        assertEquals(expected = 0, actual = connection.closeCalls)
    }

    @Test
    fun `given slow collector, when event buffer fills, then drops the oldest`() = runTest {
        // Arrange
        val producer = createProducer()
        val introduction = createIntroduction(catalogVersion = unservedCatalog)
        val dropped = introduction.copy(catalogVersion = CatalogVersion(value = "3"))
        val resume = CompletableDeferred<Unit>()
        val bufferCapacity = 64
        val collectorPaused = CompletableDeferred<Unit>()

        turbineScope {
            val events = producer.events.onEach {
                collectorPaused.complete(Unit)
                resume.await()
            }.testIn(scope = backgroundScope)

            // Act
            withTimeout(timeMillis = TEST_TIMEOUT_MILLIS) {
                producer.replyToIntroduction(introduction = introduction)
                collectorPaused.await()
                producer.replyToIntroduction(introduction = dropped)
                repeat(bufferCapacity) { producer.replyToIntroduction(introduction = introduction) }
            }
            resume.complete(Unit)

            // Assert
            val expected = ProducerEvent.Refused(kind = RefusalKind.CatalogVersionNotSupported, introduction = introduction)
            repeat(bufferCapacity + 1) {
                assertEquals(expected = expected, actual = events.awaitItem())
            }
            events.cancel()
        }
    }

    @Test
    fun `given collector throws, when a session emits, then serve returns normally`() = runTest {
        // Arrange
        val producer = createProducer()
        val introduction = createIntroduction(catalogVersion = unservedCatalog)
        val failure = IllegalStateException("collector failed")

        producer.events.onEach { throw failure }.test {
            // Act
            val reply = producer.replyToIntroduction(introduction = introduction)

            // Assert
            assertEquals(expected = failure, actual = awaitError())
            assertIs<Answer.Refused>(value = assertIs<ProducerMessage.Answered>(value = reply).answer)
        }
    }

    private fun assertMessageRefused(event: ProducerEvent, screen: String?) {
        val refused = assertIs<ProducerEvent.MessageRefused>(value = event)
        assertEquals(expected = screen, actual = refused.screen)
        assertTrue(actual = refused.reason.isNotBlank())
    }

    private suspend fun Connection.acceptSession() {
        val introduction = ConsumerMessage.Introduce(introduction = screenIntroduction())
        send(frame = CODEC.encodeFirstFrame(introduce = introduction))
        assertEquals(
            expected = ProducerMessage.Answered(answer = Answer.Accepted(contractVersion = contractOne)),
            actual = CODEC.decodeProducerMessage(frame = awaitReply()),
        )
    }

    private suspend fun Connection.openHome(): ProducerMessage.Screen {
        requestScreen(screen = HOME_SCREEN)
        return assertIs<ProducerMessage.Screen>(value = CODEC.decodeProducerMessage(frame = awaitReply()))
    }

    private suspend fun Connection.requestScreen(screen: String) {
        val request = ConsumerMessage.OpenScreen(
            screen = screen,
            viewport = Viewport(width = VIEWPORT_SIDE, height = VIEWPORT_SIDE),
        )
        send(frame = CODEC.encode(message = request))
    }

    private fun measurementsFrame(count: Int): ByteArray {
        fun frameOf(vararg ids: Int): ByteArray = CODEC.encode(
            message = ConsumerMessage.ComponentMeasured(
                revision = 1,
                components = ids.map { id -> Measurement(id = id, width = 1f, height = 1f) },
            ),
        )
        val empty = frameOf()
        val headSize = empty.size - CLOSING_BREAKS
        val frame = ByteArrayOutputStream()
        frame.write(empty, 0, headSize)
        for (id in 1..count) {
            val single = frameOf(id)
            frame.write(single, headSize, single.size - empty.size)
        }
        frame.write(empty, headSize, CLOSING_BREAKS)
        return frame.toByteArray()
    }

    private fun assertRefusal(kind: RefusalKind, reason: String, reply: ProducerMessage) {
        assertEquals(
            expected = ProducerMessage.Answered(answer = Answer.Refused(kind = kind, reason = reason)),
            actual = reply,
        )
    }

    private suspend fun Producer.replyToIntroduction(introduction: Introduction): ProducerMessage =
        replyTo(frame = CODEC.encodeFirstFrame(introduce = ConsumerMessage.Introduce(introduction = introduction)))

    private suspend fun Producer.replyTo(frame: ByteArray): ProducerMessage {
        [val server, val client] = InMemoryConnection.pair()
        client.send(frame = frame)
        server.use { serve(connection = it) }
        return CODEC.decodeProducerMessage(frame = client.awaitOnlyReply())
    }

    private suspend fun Connection.awaitOnlyReply(): ByteArray {
        lateinit var reply: ByteArray
        incoming.test {
            reply = awaitItem()
            awaitComplete()
        }
        return reply
    }

    private suspend fun Connection.awaitReply(): ByteArray {
        lateinit var reply: ByteArray
        incoming.test {
            reply = awaitItem()
            cancelAndIgnoreRemainingEvents()
        }
        return reply
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun TestScope.createProducer(
        sessionContext: CoroutineContext = StandardTestDispatcher(scheduler = testScheduler),
        codecs: Map<ContractVersion, MessageCodec> = ProducerCodecs.byContractVersion,
        limits: ProducerLimits = ProducerLimits(),
    ): Producer = DefaultProducer(
        registration = Registration(
            screens = ScreenRegistry(screens = mapOf(servedCatalog to mapOf(HOME_SCREEN to {}))),
            contractVersions = setOf(contractOne),
        ),
        limits = limits,
        environment = ProducerEnvironment(
            textLayout = fakeServerTextLayout(),
            codecs = codecs,
            sessionContext = sessionContext,
            sceneContext = StandardTestDispatcher(scheduler = testScheduler),
            measuringClock = testScheduler.timeSource,
        ),
    )

    private fun createIntroduction(
        contractVersion: ContractVersion = contractOne,
        catalogVersion: CatalogVersion = servedCatalog,
        fontVersion: FontBundleVersion? = null,
    ): Introduction = Introduction(
        contractVersion = contractVersion,
        catalogVersion = catalogVersion,
        fontVersion = fontVersion,
        app = AppIdentity(version = "1.0.0", variant = "release"),
        device = testDevice(),
    )

    private fun prefixFrame(version: ContractVersion, payload: ByteArray): ByteArray {
        val prefix = ByteBuffer.allocate(CONTRACT_VERSION_BYTES).putInt(version.value).array()
        return prefix + payload
    }

    private class FakeCodec(private val codec: MessageCodec) : MessageCodec by codec {
        val decodedMessages = mutableListOf<ConsumerMessage>()

        override fun decodeConsumerMessage(frame: ByteArray): ConsumerMessage =
            codec.decodeConsumerMessage(frame = frame).also(decodedMessages::add)
    }

    private class FakeConnection(
        override val incoming: Flow<ByteArray>,
        private val onSend: suspend () -> Unit = {},
    ) : Connection {
        val sentFrames = mutableListOf<ByteArray>()
        var closeCalls: Int = 0
            private set

        override suspend fun send(frame: ByteArray) {
            onSend()
            sentFrames += frame
        }

        override fun close() {
            closeCalls++
        }
    }
}
