package dev.tonholo.ssrcompose.producer

import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.font.FontBundleException
import dev.tonholo.ssrcompose.core.font.FontBundleManifest
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.font.FontBundleWriter
import dev.tonholo.ssrcompose.core.font.FontVersionsIndex
import dev.tonholo.ssrcompose.core.handshake.Answer
import dev.tonholo.ssrcompose.core.handshake.AppIdentity
import dev.tonholo.ssrcompose.core.handshake.ContractVersion
import dev.tonholo.ssrcompose.core.handshake.Introduction
import dev.tonholo.ssrcompose.core.handshake.RefusalKind
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.core.testing.InMemoryConnection
import dev.tonholo.ssrcompose.producer.internal.font.FakeFontResource
import dev.tonholo.ssrcompose.producer.internal.font.FakeFontResources
import dev.tonholo.ssrcompose.producer.internal.font.StartupFontBundles
import dev.tonholo.ssrcompose.producer.internal.runtime.SkikoRuntime
import dev.tonholo.ssrcompose.producer.internal.runtime.TextEngineRuntime
import dev.tonholo.ssrcompose.producer.testing.fakeServerTextLayout
import dev.tonholo.ssrcompose.producer.testing.testDevice
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextEngine
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextFont
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextIntrinsics
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextMeasurement
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextRequest
import java.io.File
import java.io.IOException
import java.net.URLClassLoader
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.jetbrains.skiko.LibraryLoadException
import org.junit.jupiter.api.io.TempDir

class ProducerStartupTest {
    @TempDir
    lateinit var root: File

    @Test
    fun `given a startup assertion error, when creating two producers, then the error escapes without caching`() {
        // Arrange
        val startupError = AssertionError("Text engine assertion failed")
        var attempts = 0
        val runtime = TextEngineRuntime(start = {
            attempts++
            throw startupError
        })

        // Act
        val first = assertFailsWith<AssertionError> {
            Producer(checkSkiko = {}, textLayout = runtime::textLayout) {}
        }
        val repeated = assertFailsWith<AssertionError> {
            Producer(checkSkiko = {}, textLayout = runtime::textLayout) {}
        }

        // Assert
        assertSame(expected = startupError, actual = first)
        assertSame(expected = startupError, actual = repeated)
        assertEquals(expected = 2, actual = attempts)
    }

    @Test
    fun `given a failed text engine start, when creating two producers, then both throw the same failure`() {
        // Arrange
        val unavailable = IllegalStateException("Text engine is unavailable")
        var attempts = 0
        val runtime = TextEngineRuntime(start = {
            attempts++
            throw unavailable
        })

        // Act
        val first = assertFailsWith<IllegalStateException> {
            Producer(checkSkiko = {}, textLayout = runtime::textLayout) {}
        }
        val repeated = assertFailsWith<IllegalStateException> {
            Producer(checkSkiko = {}, textLayout = runtime::textLayout) {}
        }

        // Assert
        assertSame(expected = unavailable, actual = first)
        assertSame(expected = first, actual = repeated)
        assertEquals(expected = 1, actual = attempts)
    }

    @Test
    fun `given Java 17, when creating a producer, then startup names Java 17 and the Java 21 requirement`() {
        // Arrange
        val runtime = TextEngineRuntime(javaVersion = { UNSUPPORTED_JAVA_VERSION }, start = {
            error("The engine should never be called on Java $UNSUPPORTED_JAVA_VERSION")
        })

        // Act
        val failure = assertFailsWith<IllegalStateException> {
            Producer(checkSkiko = {}, textLayout = runtime::textLayout) {}
        }

        // Assert
        val message = requireNotNull(failure.message)
        assertContains(charSequence = message, other = "Java $UNSUPPORTED_JAVA_VERSION")
        assertContains(charSequence = message, other = "requires Java $REQUIRED_JAVA_VERSION or later")
    }

    @Test
    fun `given a broken font bundle, when creating a producer, then it throws with the cause`() {
        // Arrange
        val bundles = brokenBundle()

        // Act
        val failure = assertFailsWith<IllegalStateException> {
            Producer(checkSkiko = {}, textLayout = { fakeServerTextLayout() }, checkFontBundles = bundles::check) {}
        }

        // Assert
        assertIs<FontBundleException>(value = failure.cause)
    }

    @Test
    fun `given a packaged font version, when apps connect, then only the app naming no font version is accepted`() =
        runTest {
            // Arrange
            val manifest = FontBundleManifest.sortedOf(version = FontBundleVersion(value = "1"), fonts = emptyList())
            val bundles = StartupFontBundles(
                resources = packagedBundle(manifest = FontBundleWriter.write(manifest = manifest)),
            )
            val producer = Producer(
                checkSkiko = {},
                textLayout = { fakeServerTextLayout() },
                checkFontBundles = bundles::check,
            ) {
                catalog(version = "1") { screen(name = "home") {} }
            }

            // Act
            val named = producer.answerTo(fontVersion = FontBundleVersion(value = "1"))
            val unnamed = producer.answerTo(fontVersion = null)

            // Assert
            assertEquals(
                expected = RefusalKind.FontVersionNotSupported,
                actual = assertIs<Answer.Refused>(value = named).kind,
            )
            assertIs<Answer.Accepted>(value = unnamed)
        }

    @Test
    fun `given missing Skiko, when creating a producer, then names the runtime and keeps the cause`() {
        // Arrange
        val missing = LibraryLoadException(message = "Missing native library")

        // Act
        val failure = assertFailsWith<IllegalStateException> {
            Producer(checkSkiko = { throw missing }) {}
        }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = "org.jetbrains.skiko:skiko-awt-runtime-")
        assertSame(expected = missing, actual = failure.cause)
    }

    @Test
    fun `given failed default loading, when checked again, then rethrows the first failure`() {
        // Arrange
        val missing = LibraryLoadException(message = "Missing native library")
        var attempts = 0
        val load = { if (attempts++ == 0) throw missing }
        val runtime = SkikoRuntime(defaultLoad = load)

        // Act
        val first = assertFailsWith<IllegalStateException> { runtime.check() }
        val repeated = assertFailsWith<IllegalStateException> { runtime.check() }
        runtime.check(load = load)

        // Assert
        assertSame(expected = first, actual = repeated)
        assertSame(expected = missing, actual = first.cause)
    }

    @Test
    fun `given an unwritable Skiko cache, when checked twice, then both checks fail with the extraction cause`() {
        // Arrange
        val unwritable = IOException("Cache directory is read-only")
        var attempts = 0
        val runtime = SkikoRuntime(defaultLoad = { if (attempts++ == 0) throw unwritable })

        // Act
        val first = assertFailsWith<IllegalStateException> { runtime.check() }
        val repeated = assertFailsWith<IllegalStateException> { runtime.check() }

        // Assert
        assertSame(expected = first, actual = repeated)
        assertSame(expected = unwritable, actual = first.cause)
    }

    @Test
    fun `given the Skiko runtime, when creating a producer, then runs configuration`() {
        // Arrange
        var configured = false

        // Act
        Producer { configured = true }

        // Assert
        assertTrue(actual = configured)
    }

    @Test
    fun `given a broken index on the context class loader, when creating a producer, then it starts`() {
        // Arrange
        root.resolve(FontVersionsIndex.PATH).apply { parentFile.mkdirs() }.writeText("{}")
        val thread = Thread.currentThread()
        val original = thread.contextClassLoader
        var configured = false

        // Act
        URLClassLoader(arrayOf(root.toURI().toURL()), original).use { loader ->
            thread.contextClassLoader = loader
            try {
                Producer { configured = true }
            } finally {
                thread.contextClassLoader = original
            }
        }

        // Assert
        assertTrue(actual = configured)
    }

    @Test
    fun `given a failing bundled font load, when creating two producers, then both throw the same IllegalStateException without retrying`() {
        // Arrange
        var loadAttempts = 0
        val engine = object : TextEngine {
            override fun loadFont(bytes: ByteArray): TextFont {
                loadAttempts++
                throw IllegalArgumentException("Bad font")
            }

            override fun measure(request: TextRequest): TextMeasurement = error(message = "Unexpected measure")

            override fun intrinsics(request: TextRequest): TextIntrinsics = error(message = "Unexpected intrinsics")
        }
        val runtime = TextEngineRuntime(start = { engine })

        // Act
        val first = assertFailsWith<IllegalStateException> {
            Producer(checkSkiko = {}, textLayout = runtime::textLayout) {}
        }
        val repeated = assertFailsWith<IllegalStateException> {
            Producer(checkSkiko = {}, textLayout = runtime::textLayout) {}
        }

        // Assert
        assertSame(expected = first, actual = repeated)
        assertEquals(expected = 1, actual = loadAttempts)
    }
}

private suspend fun Producer.answerTo(fontVersion: FontBundleVersion?): Answer = coroutineScope {
    [val server, val client] = InMemoryConnection.pair()
    val session = launch { serve(connection = server) }
    val introduction = Introduction(
        contractVersion = ContractVersion(value = 1),
        catalogVersion = CatalogVersion(value = "1"),
        fontVersion = fontVersion,
        app = AppIdentity(version = "1.0.0", variant = "release"),
        device = testDevice(),
    )
    val codec = MessageCodec.json()
    client.send(frame = codec.encodeFirstFrame(introduce = ConsumerMessage.Introduce(introduction = introduction)))
    val reply = codec.decodeProducerMessage(frame = client.incoming.first())
    client.close()
    session.join()
    assertIs<ProducerMessage.Answered>(value = reply).answer
}

private fun packagedBundle(manifest: ByteArray): FakeFontResources {
    val index = FontVersionsIndex.write(versions = listOf(FontBundleVersion(value = "1")))
    val manifestPath = "${FontVersionsIndex.FOLDER}/1/${FontBundleManifest.FILE_NAME}"
    return FakeFontResources().apply {
        put(path = FontVersionsIndex.PATH, resource = FakeFontResource { index })
        put(path = manifestPath, resource = FakeFontResource { manifest })
    }
}

private fun brokenBundle(): StartupFontBundles =
    StartupFontBundles(resources = packagedBundle(manifest = "{}".encodeToByteArray()))

private const val UNSUPPORTED_JAVA_VERSION = 17
private const val REQUIRED_JAVA_VERSION = 21
