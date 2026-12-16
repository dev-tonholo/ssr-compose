package dev.tonholo.ssrcompose.producer

import androidx.compose.runtime.Composable
import app.cash.turbine.test
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.handshake.Answer
import dev.tonholo.ssrcompose.core.handshake.AppIdentity
import dev.tonholo.ssrcompose.core.handshake.ContractVersion
import dev.tonholo.ssrcompose.core.handshake.Introduction
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.core.testing.InMemoryConnection
import dev.tonholo.ssrcompose.producer.internal.ProducerEnvironment
import dev.tonholo.ssrcompose.producer.testing.fakeServerTextLayout
import dev.tonholo.ssrcompose.producer.testing.testDevice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest

private val PRODUCER_TEST_TIMEOUT = 10.seconds

class ProducerRegistrationTest {
    @Test
    fun `given catalogs with and without screens, when building producer, then only versions with screens are served`() {
        // Arrange
        val v1 = CatalogVersion(value = "1")
        val v2 = CatalogVersion(value = "2")
        val emptyV3 = CatalogVersion(value = "3")

        // Act
        val producer = Producer {
            catalog(version = "1") {
                screen(name = "home") { }
            }
            catalog(version = "2") {
                screen(name = "home") { }
            }
            catalog(version = "3") { }
        } as DefaultProducer

        // Assert
        assertTrue(actual = producer.registration.screens.serves(catalogVersion = v1))
        assertTrue(actual = producer.registration.screens.serves(catalogVersion = v2))
        assertFalse(actual = producer.registration.screens.serves(catalogVersion = emptyV3))
    }

    @Test
    fun `given same screen name in two catalog versions, when looked up, then each version returns its own screen`() {
        // Arrange
        val v1 = CatalogVersion(value = "1")
        val v2 = CatalogVersion(value = "2")

        val contentV1: @Composable () -> Unit = {}
        val contentV2: @Composable () -> Unit = {}

        // Act
        val producer = Producer {
            catalog(version = "1") {
                screen(name = "home", content = contentV1)
            }
            catalog(version = "2") {
                screen(name = "home", content = contentV2)
            }
        } as DefaultProducer
        val screenV1 = producer.registration.screens.screen(catalogVersion = v1, name = "home")
        val screenV2 = producer.registration.screens.screen(catalogVersion = v2, name = "home")

        // Assert
        assertSame(expected = contentV1, actual = screenV1)
        assertSame(expected = contentV2, actual = screenV2)
    }

    @Test
    fun `given catalog being registered, when its block registers the same version, then rejects it`() {
        // Arrange
        val builder = ProducerBuilder()

        // Act
        val error = assertFailsWith<IllegalArgumentException> {
            builder.catalog(version = "1") { builder.catalog(version = "1") {} }
        }

        // Assert
            assertEquals(expected = "Catalog version '1' is already registered.", actual = error.message)
        builder.catalog(version = "1") {}
    }

    @Test
    fun `given duplicate catalog version, when configuring producer, then fails at once naming the version`() {
        // Arrange & Act
        val error = assertFailsWith<IllegalArgumentException> {
            Producer {
                catalog(version = "2") {
                    screen(name = "home") { }
                }
                catalog(version = "2") {
                    screen(name = "other") { }
                }
            }
        }

        // Assert
        assertTrue(actual = error.message?.contains(other = "2") == true)
    }

    @Test
    fun `given duplicate screen name in one catalog, when configuring producer, then fails at once naming the screen`() {
        // Arrange & Act
        val error = assertFailsWith<IllegalArgumentException> {
            Producer {
                catalog(version = "1") {
                    screen(name = "checkout") { }
                    screen(name = "checkout") { }
                }
            }
        }

        // Assert
        assertTrue(actual = error.message?.contains(other = "checkout") == true)
    }

    @Test
    fun `given default supportedContractVersions, when serving codec version, then accepts the introduction`() =
        runTest(timeout = PRODUCER_TEST_TIMEOUT) {
            // Arrange
            val codec = MessageCodec.json()
            [val server, val client] = InMemoryConnection.pair()
            val testEnvironment = ProducerEnvironment(
                textLayout = fakeServerTextLayout(),
                sessionContext = StandardTestDispatcher(scheduler = testScheduler),
            )
            val configuredProducer = Producer {
                catalog(version = "1") { screen(name = "home") { } }
            } as DefaultProducer
            val producer = DefaultProducer(
                registration = configuredProducer.registration,
                limits = configuredProducer.limits,
                environment = testEnvironment,
            )
            val introduction = Introduction(
                contractVersion = codec.contractVersion,
                catalogVersion = CatalogVersion(value = "1"),
                app = AppIdentity(version = "1.0.0", variant = "release"),
                device = testDevice(),
            )
            val serveJob = launch { server.use { producer.serve(connection = it) } }

            // Act
            val frame = codec.encodeFirstFrame(introduce = ConsumerMessage.Introduce(introduction = introduction))
            client.send(frame = frame)
            lateinit var reply: ByteArray
            client.incoming.test { reply = awaitItem().also { cancelAndIgnoreRemainingEvents() } }
            client.close()
            serveJob.join()

            // Assert
            assertEquals<ProducerMessage>(
                expected = ProducerMessage.Answered(answer = Answer.Accepted(contractVersion = codec.contractVersion)),
                actual = codec.decodeProducerMessage(frame = reply),
            )
        }

    @Test
    fun `given empty supportedContractVersions, when building producer, then fails at once naming contract versions`() {
        // Arrange & Act
        val error = assertFailsWith<IllegalArgumentException> {
            Producer {
                supportedContractVersions = emptySet()
            }
        }

        // Assert
        assertTrue(actual = error.message?.contains(other = "contract", ignoreCase = true) == true)
    }

    @Test
    fun `given unsupported contract version, when building producer, then fails at once naming the version`() {
        // Arrange & Act
        val error = assertFailsWith<IllegalArgumentException> {
            Producer {
                supportedContractVersions = setOf(ContractVersion(value = 99))
            }
        }

        // Assert
        assertTrue(actual = error.message?.contains(other = "99") == true)
    }

    @Test
    fun `given producer with no catalogs, when building producer, then succeeds serving nothing`() {
        // Arrange & Act
        val producer = Producer { } as DefaultProducer

        // Assert
        assertFalse(actual = producer.registration.screens.serves(catalogVersion = CatalogVersion(value = "1")))
    }
}
