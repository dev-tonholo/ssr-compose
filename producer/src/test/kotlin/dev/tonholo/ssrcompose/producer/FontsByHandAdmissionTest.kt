package dev.tonholo.ssrcompose.producer

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.font.FontBundleReader
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.handshake.Answer
import dev.tonholo.ssrcompose.core.handshake.RefusalKind
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.producer.internal.font.HeldFontsLoader
import dev.tonholo.ssrcompose.producer.internal.font.PackagedFonts
import dev.tonholo.ssrcompose.producer.internal.font.RobotoFace
import dev.tonholo.ssrcompose.producer.internal.runtime.TextEngineRuntime
import dev.tonholo.ssrcompose.producer.internal.session.HOME
import dev.tonholo.ssrcompose.producer.internal.session.withClient
import dev.tonholo.ssrcompose.producer.internal.text.ServerTextLayout
import dev.tonholo.ssrcompose.producer.testing.FakeLoadingTextEngine
import dev.tonholo.ssrcompose.producer.testing.OPEN_SANS_FILE
import dev.tonholo.ssrcompose.producer.testing.ROBOTO_REGULAR_FILE
import dev.tonholo.ssrcompose.producer.testing.ShownText
import dev.tonholo.ssrcompose.producer.testing.fakeServerTextLayout
import dev.tonholo.ssrcompose.producer.testing.robotoStyle
import dev.tonholo.ssrcompose.producer.testing.testServerTextLayout
import dev.tonholo.ssrcompose.producer.testing.testTextEngine
import dev.tonholo.ssrcompose.producer.text.layoutlib.TextEngine
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

private const val BRAND = "brand"
private const val NAME_AFTER_BRAND = "zeta"
private const val TEXT = "Producer fonts"
private const val TEXT_SIZE_SP = 16
private const val REGULAR = 400
private val VERSION_1 = FontBundleVersion(value = "1")
private val VERSION_2 = FontBundleVersion(value = "2")

class FontsByHandAdmissionTest {
    @Test
    fun `given fonts by hand, when an app names that version, then its text is measured with them`() = runTest {
        // Arrange
        val bytes = resourceBytes(file = OPEN_SANS_FILE)
        val producer = producerWith(loader = realLoader()) {
            brandFonts(version = VERSION_1, bytes = bytes)
            home { BrandAndRobotoTexts() }
        }

        // Act
        val screen = openHome(producer = producer, version = VERSION_1)

        // Assert
        assertBrandIsNotMeasuredAsRoboto(screen = screen)
    }

    @Test
    fun `given bytes changed after the call, when a screen is measured, then it uses them as they were given`() =
        runTest {
            // Arrange
            val bytes = resourceBytes(file = OPEN_SANS_FILE)
            val producer = producerWith(loader = realLoader()) {
                brandFonts(version = VERSION_1, bytes = bytes)
                bytes.fill(element = 0)
                home { BrandAndRobotoTexts() }
            }

            // Act
            val screen = openHome(producer = producer, version = VERSION_1)

            // Assert
            assertBrandIsNotMeasuredAsRoboto(screen = screen)
        }

    @Test
    fun `given one file by hand under two names, when a screen uses it, then its text names the first by name`() =
        runTest {
            // Arrange
            val bytes = resourceBytes(file = OPEN_SANS_FILE)
            val producer = producerWith(loader = realLoader()) {
                fonts(version = VERSION_1.value) {
                    family(name = NAME_AFTER_BRAND) { font(bytes = bytes, weight = REGULAR) }
                    family(name = BRAND) { font(bytes = bytes, weight = REGULAR) }
                }
                home { BrandAndRobotoTexts() }
            }

            // Act
            val screen = openHome(producer = producer, version = VERSION_1)

            // Assert
            val text = assertIs<DocumentNode.Text>(value = screen.content.root.children.first())
            assertEquals(expected = BRAND, actual = text.style.family)
        }

    @Test
    fun `given a packaged version, when it is also given by hand, then creating the producer fails naming it`() {
        // Arrange
        val loader = packagedLoader(engine = FakeLoadingTextEngine(), version = VERSION_1)

        // Act
        val failure = assertFailsWith<IllegalArgumentException> {
            producerWith(loader = loader) {
                brandFonts(version = VERSION_1, bytes = resourceBytes(file = OPEN_SANS_FILE))
            }
        }

        // Assert
        assertContains(charSequence = requireNotNull(failure.message), other = "'${VERSION_1.value}'")
    }

    @Test
    fun `given bytes that are no font, when the producer is created, then it fails naming the face`() {
        // Arrange
        val bytes = "not a font".encodeToByteArray()

        // Act
        val failure = assertFailsWith<IllegalStateException> {
            producerWith(loader = realLoader()) { brandFonts(version = VERSION_1, bytes = bytes) }
        }

        // Assert
        val message = requireNotNull(failure.message)
        assertContains(charSequence = message, other = "font version 1, family brand, face brand/400-normal ")
        assertFalse(actual = "ssrFontResources" in message, message = message)
    }

    @Test
    fun `given a font by hand over 16 MiB, when the producer is created, then it fails naming the face`() {
        // Arrange
        val bytes = resourceBytes(file = OPEN_SANS_FILE)
            .copyOf(newSize = FontBundleReader.FONT_FILE_SIZE_CAP.toInt() + 1)

        // Act
        val failure = assertFailsWith<IllegalStateException> {
            producerWith(loader = realLoader()) { brandFonts(version = VERSION_1, bytes = bytes) }
        }

        // Assert
        val message = requireNotNull(failure.message)
        assertContains(charSequence = message, other = "brand/400-normal")
        assertContains(charSequence = message, other = "larger than")
    }

    @Test
    fun `given two producers, when only one has fonts by hand, then the other refuses their version`() = runTest {
        // Arrange
        val shared = sharedFonts(loader = realLoader())
        producerOn(fonts = shared) {
            brandFonts(version = VERSION_1, bytes = resourceBytes(file = OPEN_SANS_FILE))
        }
        val other = producerOn(fonts = shared) { home {} }

        // Act
        val answer = other.firstAnswerTo(version = VERSION_1)

        // Assert
        assertEquals(
            expected = RefusalKind.FontVersionNotSupported,
            actual = assertIs<Answer.Refused>(value = answer).kind,
        )
    }

    @Test
    fun `given a packaged file, when it is given by hand too, then the engine loads it once`() {
        // Arrange
        val engine = FakeLoadingTextEngine()
        val loader = packagedLoader(engine = engine, version = VERSION_1)

        // Act
        producerWith(loader = loader, textLayout = { fakeServerTextLayout() }) {
            brandFonts(version = VERSION_2, bytes = resourceBytes(file = OPEN_SANS_FILE))
        }

        // Assert
        assertEquals(expected = 1, actual = engine.loadedFiles.size)
    }

    @Test
    fun `given a built-in file, when it is given by hand, then the engine loads it once`() {
        // Arrange
        val engine = FakeLoadingTextEngine()
        val runtime = TextEngineRuntime(start = { engine })

        // Act
        producerOn(fonts = PackagedFonts.loadedOn(runtime = runtime)) {
            brandFonts(version = VERSION_1, bytes = RobotoFace.Regular.readBytes())
        }

        // Assert
        assertEquals(expected = RobotoFace.entries.size, actual = engine.loadedFiles.size)
    }

    @Test
    fun `given fonts by hand and packaged, when an app changes version, then the screen names the new one`() =
        runTest {
            // Arrange
            val loader = packagedLoader(engine = testTextEngine(), version = VERSION_1, file = ROBOTO_REGULAR_FILE)
            val producer = producerWith(loader = loader) {
                brandFonts(version = VERSION_2, bytes = resourceBytes(file = OPEN_SANS_FILE))
                home { ShownText(text = TEXT) }
            }
            var changed: ProducerMessage.Screen? = null

            // Act
            withClient(producer = producer, introduction = introductionNaming(version = VERSION_1)) { client ->
                val first = client.open(screen = HOME)
                client.send(message = ConsumerMessage.ScreenApplied(revision = first.revision, shown = true))
                client.send(message = ConsumerMessage.FontVersionChanged(fontVersion = VERSION_2))
                changed = client.awaitScreen()
            }

            // Assert
            assertEquals(expected = VERSION_2, actual = checkNotNull(changed).fontVersion)
        }
}

@Composable
private fun BrandAndRobotoTexts() {
    val brand = LocalConsumer.current.fonts.family(name = BRAND)
    Column {
        ScaledBasicText(text = TEXT, style = robotoStyle(sizeSp = TEXT_SIZE_SP).copy(fontFamily = brand))
        ScaledBasicText(text = TEXT, style = robotoStyle(sizeSp = TEXT_SIZE_SP))
    }
}

private fun assertBrandIsNotMeasuredAsRoboto(screen: ProducerMessage.Screen) {
    [val brand, val roboto] = screen.content.root.children.map { node -> assertIs<DocumentNode.Text>(value = node) }
    assertEquals(expected = BRAND, actual = brand.style.family)
    assertNotEquals(illegal = roboto.width, actual = brand.width)
}

private suspend fun TestScope.openHome(producer: Producer, version: FontBundleVersion): ProducerMessage.Screen {
    var screen: ProducerMessage.Screen? = null
    withClient(producer = producer, introduction = introductionNaming(version = version)) { client ->
        screen = client.open(screen = HOME)
    }
    return checkNotNull(screen)
}

private fun ProducerBuilder.brandFonts(version: FontBundleVersion, bytes: ByteArray) {
    fonts(version = version.value) {
        family(name = BRAND) { font(bytes = bytes, weight = REGULAR) }
    }
}

private fun ProducerBuilder.home(content: @Composable () -> Unit) {
    catalog(version = "1") { screen(name = HOME, content = content) }
}

private fun resourceBytes(file: String): ByteArray =
    checkNotNull(FontsByHandAdmissionTest::class.java.classLoader.getResourceAsStream(file))
        .use { stream -> stream.readBytes() }

/** A loader over no packaged bundle, on the engine of [testServerTextLayout]. */
private fun realLoader(): HeldFontsLoader =
    HeldFontsLoader(engine = testTextEngine(), resources = packagedVersions(versions = emptyArray()))

private fun packagedLoader(
    engine: TextEngine,
    version: FontBundleVersion,
    file: String = OPEN_SANS_FILE,
): HeldFontsLoader =
    HeldFontsLoader(engine = engine, resources = packagedVersions(versions = arrayOf(version to file)))

private fun sharedFonts(loader: HeldFontsLoader) =
    PackagedFonts(textLayout = ::testServerTextLayout, loader = { loader })

private fun producerOn(fonts: PackagedFonts, configure: ProducerBuilder.() -> Unit): Producer =
    Producer(checkSkiko = {}, fonts = fonts, configure = configure)

private fun producerWith(
    loader: HeldFontsLoader,
    textLayout: () -> ServerTextLayout = ::testServerTextLayout,
    configure: ProducerBuilder.() -> Unit,
): Producer = producerOn(fonts = PackagedFonts(textLayout = textLayout, loader = { loader }), configure = configure)
