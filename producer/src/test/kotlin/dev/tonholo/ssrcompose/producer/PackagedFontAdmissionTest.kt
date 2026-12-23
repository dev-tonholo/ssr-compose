package dev.tonholo.ssrcompose.producer

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.fingerprint.Fingerprint
import dev.tonholo.ssrcompose.core.font.FontBundleManifest
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.font.FontBundleWriter
import dev.tonholo.ssrcompose.core.font.FontEntry
import dev.tonholo.ssrcompose.core.font.FontVersionsIndex
import dev.tonholo.ssrcompose.core.handshake.Answer
import dev.tonholo.ssrcompose.core.handshake.RefusalKind
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.core.testing.InMemoryConnection
import dev.tonholo.ssrcompose.producer.internal.font.FakeFontResource
import dev.tonholo.ssrcompose.producer.internal.font.FakeFontResources
import dev.tonholo.ssrcompose.producer.internal.font.HeldFontsLoader
import dev.tonholo.ssrcompose.producer.internal.font.PackagedFonts
import dev.tonholo.ssrcompose.producer.internal.session.CODEC
import dev.tonholo.ssrcompose.producer.internal.session.HOME
import dev.tonholo.ssrcompose.producer.internal.session.screenIntroduction
import dev.tonholo.ssrcompose.producer.internal.session.withClient
import dev.tonholo.ssrcompose.producer.testing.OPEN_SANS_FILE
import dev.tonholo.ssrcompose.producer.testing.ROBOTO_REGULAR_FILE
import dev.tonholo.ssrcompose.producer.testing.ShownText
import dev.tonholo.ssrcompose.producer.testing.robotoStyle
import dev.tonholo.ssrcompose.producer.testing.testServerTextLayout
import dev.tonholo.ssrcompose.producer.testing.testTextEngine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest

private const val BRAND = "brand"
private const val TEXT = "Producer fonts"
private const val TEXT_SIZE_SP = 16
private val VERSION_1 = FontBundleVersion(value = "1")
private val VERSION_2 = FontBundleVersion(value = "2")
private val UNHELD = FontBundleVersion(value = "unheld")

class PackagedFontAdmissionTest {
    @Test
    fun `given a packaged version, when an app names it, then it is accepted and its text is measured with it`() =
        runTest {
            // Arrange
            val producer = packagedProducer(VERSION_1 to OPEN_SANS_FILE) { BrandAndRobotoTexts() }
            var screen: ProducerMessage.Screen? = null

            // Act
            withClient(producer = producer, introduction = introductionNaming(version = VERSION_1)) { client ->
                screen = client.open(screen = HOME)
            }

            // Assert
            [val brand, val roboto] = checkNotNull(screen).content.root.children.map { node ->
                assertIs<DocumentNode.Text>(value = node)
            }
            assertEquals(expected = BRAND, actual = brand.style.family)
            assertNotEquals(illegal = roboto.width, actual = brand.width)
        }

    @Test
    fun `given a packaged version, when an app names another one, then it is refused`() = runTest {
        // Arrange
        val producer = packagedProducer(VERSION_1 to OPEN_SANS_FILE) {}

        // Act
        val answer = producer.firstAnswerTo(version = UNHELD)

        // Assert
        assertEquals(
            expected = RefusalKind.FontVersionNotSupported,
            actual = assertIs<Answer.Refused>(value = answer).kind,
        )
    }

    @Test
    fun `given two packaged versions, when an app changes to the other one, then the screen names it`() = runTest {
        // Arrange
        val producer = packagedProducer(VERSION_1 to ROBOTO_REGULAR_FILE, VERSION_2 to OPEN_SANS_FILE) {
            ShownText(text = TEXT)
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

internal fun introductionNaming(version: FontBundleVersion) = screenIntroduction().copy(fontVersion = version)

private fun packagedProducer(
    vararg versions: Pair<FontBundleVersion, String>,
    home: @Composable () -> Unit,
): Producer {
    val loader = HeldFontsLoader(engine = testTextEngine(), resources = packagedVersions(versions = versions))
    return Producer(
        checkSkiko = {},
        fonts = PackagedFonts(textLayout = ::testServerTextLayout, loader = { loader }),
    ) {
        catalog(version = "1") { screen(name = HOME) { home() } }
    }
}

/** A packaged bundle for each version, whose family [BRAND] is the one font file given for it. */
internal fun packagedVersions(versions: Array<out Pair<FontBundleVersion, String>>): FakeFontResources {
    val resources = FakeFontResources()
    val index = FontVersionsIndex.write(versions = versions.map { [version, _] -> version })
    resources.put(path = FontVersionsIndex.PATH, resource = FakeFontResource { index })
    versions.forEach { [version, file] ->
        val bytes = checkNotNull(FakeFontResources::class.java.classLoader.getResourceAsStream(file))
            .use { stream -> stream.readBytes() }
        val entry = FontEntry(
            family = BRAND,
            weight = 400,
            italic = false,
            file = FontEntry.fileNameOf(family = BRAND, weight = 400, italic = false, extension = "ttf"),
            fingerprint = Fingerprint.of(bytes = bytes),
        )
        val manifest = FontBundleWriter.write(
            manifest = FontBundleManifest.sortedOf(version = version, fonts = listOf(entry)),
        )
        val folder = "${FontVersionsIndex.FOLDER}/${version.value}"
        resources.put(path = "$folder/${FontBundleManifest.FILE_NAME}", resource = FakeFontResource { manifest })
        resources.put(path = "$folder/${entry.file}", resource = FakeFontResource { bytes })
    }
    return resources
}

internal suspend fun Producer.firstAnswerTo(version: FontBundleVersion): Answer = coroutineScope {
    [val server, val client] = InMemoryConnection.pair()
    val session = launch { serve(connection = server) }
    val introduce = ConsumerMessage.Introduce(introduction = introductionNaming(version = version))
    client.send(frame = CODEC.encodeFirstFrame(introduce = introduce))
    val reply = CODEC.decodeProducerMessage(frame = client.incoming.first())
    client.close()
    session.join()
    assertIs<ProducerMessage.Answered>(value = reply).answer
}
