package dev.tonholo.ssrcompose.consumer

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import dev.tonholo.ssrcompose.consumer.internal.session.ACCEPTED
import dev.tonholo.ssrcompose.consumer.internal.session.FakeConnection
import dev.tonholo.ssrcompose.consumer.internal.session.SCREEN
import dev.tonholo.ssrcompose.consumer.testing.awaitText
import dev.tonholo.ssrcompose.consumer.testing.componentNode
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.familyOf
import dev.tonholo.ssrcompose.consumer.testing.renderUntil
import dev.tonholo.ssrcompose.consumer.testing.runSsrScreen
import dev.tonholo.ssrcompose.consumer.testing.textNode
import dev.tonholo.ssrcompose.consumer.testing.withSlot
import dev.tonholo.ssrcompose.consumer.testing.withTraceCount
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.collections.immutable.persistentMapOf

private const val BRAND = "brand"
private const val CARD = "card"
private const val SLOT = "content"
private const val TEXT_TRACE = "dev.tonholo.ssrcompose.consumer.internal.document.DocumentText"
private const val ROBOTO = "/fonts/ttf/Roboto/Roboto-Regular.ttf"
private const val TEXT_ID = 2
private const val OTHER_TEXT_ID = 3
private const val CARD_ID = 4
private const val SLOT_TEXT_ID = 5
private const val FIRST_TEXT = "Laid out first"
private const val NEXT_TEXT = "Laid out next"
private const val KEPT_TEXT = "Unchanged"
private const val SLOT_TEXT = "In the slot"
private const val FIRST_REVISION = 1L
private const val SECOND_REVISION = 2L
private val FIRST = FontBundleVersion(value = "1")
private val SECOND = FontBundleVersion(value = "2")
private val THIRD = FontBundleVersion(value = "3")
private val FIRST_FONTS = brandFonts(version = FIRST, family = FontFamily.Serif)
private val SECOND_FONTS = brandFonts(version = SECOND, family = FontFamily.Monospace)
private val THIRD_FONTS = brandFonts(version = THIRD, family = FontFamily.Cursive)
private val FIRST_DOCUMENT = documentOf(brandText(text = FIRST_TEXT))
private val NEXT_DOCUMENT = documentOf(brandText(text = NEXT_TEXT))

class SsrScreenFontVersionTest {
    @Test
    fun `given a session, when the version changes, then it is sent once and the session does not restart`() {
        // Arrange
        val connection = connectionShowing(document = FIRST_DOCUMENT)
        val fonts = mutableStateOf<AppFonts?>(value = FIRST_FONTS)
        var followed = false

        // Act
        runSsrScreen(connection = connection, fonts = { fonts.value }) { scene ->
            scene.awaitText(text = FIRST_TEXT)
            scene.switch(fonts = fonts, to = SECOND_FONTS, connection = connection)
            connection.deliver(
                message = screenOf(document = NEXT_DOCUMENT, revision = SECOND_REVISION, version = SECOND),
            )
            followed = scene.awaitText(text = NEXT_TEXT)
        }

        // Assert
        assertTrue(actual = followed, message = "The conversation did not go on after the version changed")
        val changes = connection.messagesAfterIntroduction().filterIsInstance<ConsumerMessage.FontVersionChanged>()
        assertEquals(expected = listOf(ConsumerMessage.FontVersionChanged(fontVersion = SECOND)), actual = changes)
    }

    @Test
    fun `given a shown document, when the app switches version, then it keeps its fonts until a screen names it`() {
        // Arrange
        val connection = connectionShowing(document = FIRST_DOCUMENT)
        val fonts = mutableStateOf<AppFonts?>(value = FIRST_FONTS)
        var kept: FontFamily? = null
        var next: FontFamily? = null

        // Act
        runSsrScreen(connection = connection, fonts = { fonts.value }) { scene ->
            scene.awaitText(text = FIRST_TEXT)
            scene.switch(fonts = fonts, to = SECOND_FONTS, connection = connection)
            scene.render().close()
            kept = scene.familyOf(text = FIRST_TEXT)
            connection.deliver(
                message = screenOf(document = NEXT_DOCUMENT, revision = SECOND_REVISION, version = SECOND),
            )
            scene.awaitText(text = NEXT_TEXT)
            next = scene.familyOf(text = NEXT_TEXT)
        }

        // Assert
        assertEquals(expected = FontFamily.Serif to FontFamily.Monospace, actual = kept to next)
    }

    @Test
    fun `given three versions sent, when a screen names the middle one, then it is drawn with it`() {
        // Arrange
        val connection = connectionShowing(document = FIRST_DOCUMENT)
        val fonts = mutableStateOf<AppFonts?>(value = FIRST_FONTS)
        var drawn: FontFamily? = null

        // Act
        runSsrScreen(connection = connection, fonts = { fonts.value }) { scene ->
            scene.awaitText(text = FIRST_TEXT)
            scene.switch(fonts = fonts, to = SECOND_FONTS, connection = connection)
            scene.switch(fonts = fonts, to = THIRD_FONTS, connection = connection)
            connection.deliver(
                message = screenOf(document = NEXT_DOCUMENT, revision = SECOND_REVISION, version = SECOND),
            )
            scene.awaitText(text = NEXT_TEXT)
            drawn = scene.familyOf(text = NEXT_TEXT)
        }

        // Assert
        assertEquals(expected = FontFamily.Monospace, actual = drawn)
    }

    @Test
    fun `given the same version, when its families change, then only the next screen is drawn with them`() {
        // Arrange
        val connection = connectionShowing(document = FIRST_DOCUMENT)
        val fonts = mutableStateOf<AppFonts?>(value = FIRST_FONTS)
        var kept: FontFamily? = null
        var next: FontFamily? = null

        // Act
        runSsrScreen(connection = connection, fonts = { fonts.value }) { scene ->
            scene.awaitText(text = FIRST_TEXT)
            fonts.value = brandFonts(version = FIRST, family = FontFamily.Monospace)
            scene.render().close()
            scene.render().close()
            kept = scene.familyOf(text = FIRST_TEXT)
            connection.deliver(
                message = screenOf(document = NEXT_DOCUMENT, revision = SECOND_REVISION, version = FIRST),
            )
            scene.awaitText(text = NEXT_TEXT)
            next = scene.familyOf(text = NEXT_TEXT)
        }

        // Assert
        assertEquals(expected = FontFamily.Serif to FontFamily.Monospace, actual = kept to next)
    }

    @Test
    fun `given a pending screen of a new version, when it is confirmed, then it is drawn with that version`() {
        // Arrange
        val connection = connectionShowing(document = FIRST_DOCUMENT)
        val fonts = mutableStateOf<AppFonts?>(value = FIRST_FONTS)
        var drawn: FontFamily? = null

        // Act
        runSsrScreen(connection = connection, fonts = { fonts.value }) { scene ->
            scene.awaitText(text = FIRST_TEXT)
            scene.switch(fonts = fonts, to = SECOND_FONTS, connection = connection)
            val pending =
                screenOf(document = NEXT_DOCUMENT, revision = SECOND_REVISION, version = SECOND, pending = true)
            connection.deliver(message = pending)
            scene.awaitText(text = NEXT_TEXT)
            drawn = scene.familyOf(text = NEXT_TEXT)
        }

        // Assert
        assertEquals(expected = FontFamily.Monospace, actual = drawn)
    }

    @Test
    fun `given a component with remembered state, when the shown version changes, then the state is kept`() {
        // Arrange
        val card = componentNode(id = CARD_ID, name = CARD)
        val connection = connectionShowing(document = documentOf(card, brandText(text = FIRST_TEXT)))
        val fonts = mutableStateOf<AppFonts?>(value = FIRST_FONTS)
        var created = 0
        val bindings = ComponentBindings { bind(name = CARD) { remember { created++ } } }
        var drawn: FontFamily? = null

        // Act
        runSsrScreen(connection = connection, bindings = bindings, fonts = { fonts.value }) { scene ->
            scene.awaitText(text = FIRST_TEXT)
            scene.switch(fonts = fonts, to = SECOND_FONTS, connection = connection)
            val next = documentOf(card, brandText(text = NEXT_TEXT))
            connection.deliver(message = screenOf(document = next, revision = SECOND_REVISION, version = SECOND))
            scene.awaitText(text = NEXT_TEXT)
            drawn = scene.familyOf(text = NEXT_TEXT)
        }

        // Assert
        assertEquals(expected = FontFamily.Monospace to 1, actual = drawn to created)
    }

    @Test
    fun `given a new revision of the same version, when shown, then unchanged texts do not recompose`() {
        // Arrange
        val kept = textNode(id = OTHER_TEXT_ID, family = BRAND, text = KEPT_TEXT)
        val connection = connectionShowing(document = documentOf(brandText(text = FIRST_TEXT), kept))
        val next = documentOf(brandText(text = NEXT_TEXT), kept)
        var textBodies = 0

        // Act
        withTraceCount(matches = { info -> info.startsWith(prefix = TEXT_TRACE) }) { work ->
            runSsrScreen(connection = connection, fonts = { FIRST_FONTS }) { scene ->
                scene.awaitText(text = FIRST_TEXT)
                work.reset()
                connection.deliver(message = screenOf(document = next, revision = SECOND_REVISION, version = FIRST))
                scene.awaitText(text = NEXT_TEXT)
                scene.render().close()
                textBodies = work.value
            }
        }

        // Assert
        assertEquals(expected = 1, actual = textBodies)
    }

    @Test
    fun `given a pending screen of another version, when both are composed, then each has its own families`() {
        // Arrange
        val loaded = mutableSetOf<FontBundleVersion>()
        val firstFamily = recordedFamily(version = FIRST, loaded = loaded)
        val fonts = mutableStateOf<AppFonts?>(value = brandFonts(version = FIRST, family = firstFamily))
        val secondFonts = brandFonts(version = SECOND, family = recordedFamily(version = SECOND, loaded = loaded))
        val connection = connectionShowing(document = FIRST_DOCUMENT)
        val card = componentNode(id = CARD_ID, name = CARD)
            .copy(measured = false)
            .withSlot(textNode(id = SLOT_TEXT_ID, family = BRAND, text = SLOT_TEXT))
        val bindings = ComponentBindings { bind(name = CARD) { scope -> scope.slot(name = SLOT)() } }
        var shown: FontFamily? = null
        var measured = false

        // Act
        runSsrScreen(connection = connection, bindings = bindings, fonts = { fonts.value }) { scene ->
            scene.awaitText(text = FIRST_TEXT)
            scene.switch(fonts = fonts, to = secondFonts, connection = connection)
            val pending =
                screenOf(document = documentOf(card), revision = SECOND_REVISION, version = SECOND, pending = true)
            connection.deliver(message = pending)
            measured = scene.renderUntil { SECOND in loaded }
            scene.render().close()
            shown = scene.familyOf(text = FIRST_TEXT)
        }

        // Assert
        assertTrue(actual = measured, message = "The pending text was never set in its own family")
        assertEquals(expected = firstFamily, actual = shown)
    }
}

private fun brandFonts(version: FontBundleVersion, family: FontFamily) =
    AppFonts(version = version, families = persistentMapOf(BRAND to family))

/** A family that adds [version] to [loaded] once a text is laid out in it. */
private fun recordedFamily(version: FontBundleVersion, loaded: MutableSet<FontBundleVersion>) = FontFamily(
    Font(
        identity = "recorded:${version.value}",
        getData = {
            loaded += version
            checkNotNull(AppFonts::class.java.getResourceAsStream(ROBOTO)).use { stream -> stream.readBytes() }
        },
        weight = FontWeight.Normal,
    ),
)

private fun brandText(text: String): DocumentNode.Text = textNode(id = TEXT_ID, family = BRAND, text = text)

private fun screenOf(
    document: ScreenDocument,
    revision: Long,
    version: FontBundleVersion,
    pending: Boolean = false,
) = ProducerMessage.Screen(
    screen = SCREEN,
    revision = revision,
    pending = pending,
    fontVersion = version,
    content = document,
)

private fun connectionShowing(document: ScreenDocument) = FakeConnection().also { connection ->
    connection.deliver(message = ACCEPTED)
    connection.deliver(message = screenOf(document = document, revision = FIRST_REVISION, version = FIRST))
}

/** Passes [to] as the app's fonts and draws frames until its version has left for the producer. */
private suspend fun ImageComposeScene.switch(fonts: MutableState<AppFonts?>, to: AppFonts, connection: FakeConnection) {
    fonts.value = to
    renderUntil {
        connection.messagesAfterIntroduction().any { message ->
            message is ConsumerMessage.FontVersionChanged && message.fontVersion == to.version
        }
    }
}
