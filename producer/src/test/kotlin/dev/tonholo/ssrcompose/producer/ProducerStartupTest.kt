package dev.tonholo.ssrcompose.producer

import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.fingerprint.Fingerprint
import dev.tonholo.ssrcompose.core.font.FontBundleException
import dev.tonholo.ssrcompose.core.font.FontBundleManifest
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.font.FontBundleWriter
import dev.tonholo.ssrcompose.core.font.FontEntry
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
import dev.tonholo.ssrcompose.producer.internal.font.HeldFonts
import dev.tonholo.ssrcompose.producer.internal.font.HeldFontsLoader
import dev.tonholo.ssrcompose.producer.internal.font.PackagedFonts
import dev.tonholo.ssrcompose.producer.internal.font.RobotoFace
import dev.tonholo.ssrcompose.producer.internal.runtime.SkikoRuntime
import dev.tonholo.ssrcompose.producer.internal.runtime.TextEngineRuntime
import dev.tonholo.ssrcompose.producer.testing.FakeLoadingTextEngine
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
            startOn(runtime = runtime)
        }
        val repeated = assertFailsWith<AssertionError> {
            startOn(runtime = runtime)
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
            startOn(runtime = runtime)
        }
        val repeated = assertFailsWith<IllegalStateException> {
            startOn(runtime = runtime)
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
            startOn(runtime = runtime)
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
            startWith(packagedFonts = packagedFontsOf(loader = bundles))
        }

        // Assert
        assertIs<FontBundleException>(value = failure.cause)
    }

    @Test
    fun `given a packaged font version, when apps connect, then only the app naming no font version is accepted`() =
        runTest {
            // Arrange
            val manifest = FontBundleManifest.sortedOf(version = FontBundleVersion(value = "1"), fonts = emptyList())
            val bundles = HeldFontsLoader(
                engine = FakeLoadingTextEngine(),
                resources = packagedBundle(manifest = FontBundleWriter.write(manifest = manifest)),
            )
            val producer = Producer(
                checkSkiko = {},
                fonts = packagedFontsOf(loader = bundles),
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
    fun `given two producers with the same packaged fonts, when both start, then each file is loaded once`() {
        // Arrange
        val engine = FakeLoadingTextEngine()
        val packagedFonts = packagedFontsOf(loader = HeldFontsLoader(engine = engine, resources = fontBundle()))

        // Act
        repeat(times = 2) { startWith(packagedFonts = packagedFonts) }

        // Assert
        assertEquals(expected = 1, actual = engine.loadedFiles.size)
    }

    @Test
    fun `given a packaged font that is a built-in one, when a producer starts, then its file is loaded once`() {
        // Arrange
        val engine = FakeLoadingTextEngine()
        val runtime = TextEngineRuntime(start = { engine })

        // Act
        startWith(packagedFonts = PackagedFonts.loadedOn(runtime = runtime, resources = fontBundle()))

        // Assert
        assertEquals(expected = RobotoFace.entries.size, actual = engine.loadedFiles.size)
    }

    @Test
    fun `given packaged fonts, when two producers ask for the text layout, then they share one`() {
        // Arrange
        val packagedFonts = packagedFontsOf(
            loader = HeldFontsLoader(engine = FakeLoadingTextEngine(), resources = fontBundle()),
        )

        // Act
        val layouts = List(size = 2) { packagedFonts.textLayout() }

        // Assert
        assertSame(expected = layouts.first(), actual = layouts.last())
    }

    @Test
    fun `given packaged fonts that failed to load, when another producer starts, then they are loaded again`() {
        // Arrange
        var refusesFonts = true
        val engine = FakeLoadingTextEngine(refuses = { refusesFonts })
        val packagedFonts = packagedFontsOf(loader = HeldFontsLoader(engine = engine, resources = fontBundle()))
        assertFailsWith<IllegalStateException> { startWith(packagedFonts = packagedFonts) }
        refusesFonts = false

        // Act
        startWith(packagedFonts = packagedFonts)

        // Assert
        assertEquals(expected = 1, actual = engine.loadedFiles.size)
    }

    @Test
    fun `given a bundle whose files are loaded, when an app names that version, then it is still refused`() = runTest {
        // Arrange
        val engine = FakeLoadingTextEngine()
        val producer = Producer(
            checkSkiko = {},
            fonts = packagedFontsOf(loader = HeldFontsLoader(engine = engine, resources = fontBundle())),
        ) {
            catalog(version = "1") { screen(name = "home") {} }
        }

        // Act
        val named = producer.answerTo(fontVersion = FontBundleVersion(value = "1"))

        // Assert
        assertEquals(expected = 1, actual = engine.loadedFiles.size)
        assertEquals(
            expected = RefusalKind.FontVersionNotSupported,
            actual = assertIs<Answer.Refused>(value = named).kind,
        )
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
            startOn(runtime = runtime)
        }
        val repeated = assertFailsWith<IllegalStateException> {
            startOn(runtime = runtime)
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

private fun startOn(runtime: TextEngineRuntime, configure: ProducerBuilder.() -> Unit = {}) = Producer(
    checkSkiko = {},
    fonts = PackagedFonts(textLayout = runtime::textLayout, load = { HeldFonts.Empty }),
    configure = configure,
)

private fun startWith(packagedFonts: PackagedFonts) = Producer(checkSkiko = {}, fonts = packagedFonts) {}

private fun packagedFontsOf(loader: HeldFontsLoader) =
    PackagedFonts(textLayout = { fakeServerTextLayout() }, load = loader::load)

private fun packagedBundle(manifest: ByteArray): FakeFontResources {
    val index = FontVersionsIndex.write(versions = listOf(FontBundleVersion(value = "1")))
    val manifestPath = "${FontVersionsIndex.FOLDER}/1/${FontBundleManifest.FILE_NAME}"
    return FakeFontResources().apply {
        put(path = FontVersionsIndex.PATH, resource = FakeFontResource { index })
        put(path = manifestPath, resource = FakeFontResource { manifest })
    }
}

/** Version 1 with the regular Roboto file as its only face. */
private fun fontBundle(): FakeFontResources {
    val bytes = RobotoFace.Regular.readBytes()
    val entry = FontEntry(
        family = "brand",
        weight = 400,
        italic = false,
        file = FontEntry.fileNameOf(family = "brand", weight = 400, italic = false, extension = "ttf"),
        fingerprint = Fingerprint.of(bytes = bytes),
    )
    val manifest = FontBundleManifest.sortedOf(version = FontBundleVersion(value = "1"), fonts = listOf(entry))
    return packagedBundle(manifest = FontBundleWriter.write(manifest = manifest)).apply {
        put(path = "${FontVersionsIndex.FOLDER}/1/${entry.file}", resource = FakeFontResource { bytes })
    }
}

private fun brokenBundle(): HeldFontsLoader =
    HeldFontsLoader(
        engine = FakeLoadingTextEngine(),
        resources = packagedBundle(manifest = "{}".encodeToByteArray()),
    )

private const val UNSUPPORTED_JAVA_VERSION = 17
private const val REQUIRED_JAVA_VERSION = 21
