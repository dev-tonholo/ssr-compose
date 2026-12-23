package dev.tonholo.ssrcompose.consumer

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.text.font.FontFamily
import dev.tonholo.ssrcompose.consumer.internal.session.ACCEPTED
import dev.tonholo.ssrcompose.consumer.internal.session.FakeConnection
import dev.tonholo.ssrcompose.consumer.internal.session.SCREEN
import dev.tonholo.ssrcompose.consumer.testing.awaitText
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.renderUntil
import dev.tonholo.ssrcompose.consumer.testing.runSsrScreen
import dev.tonholo.ssrcompose.consumer.testing.textNode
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
private const val TEXT_ID = 2
private const val FIRST_TEXT = "Laid out first"
private const val NEXT_TEXT = "Laid out next"
private const val FIRST_REVISION = 1L
private const val SECOND_REVISION = 2L
private val FIRST = FontBundleVersion(value = "1")
private val SECOND = FontBundleVersion(value = "2")
private val FIRST_FONTS = brandFonts(version = FIRST, family = FontFamily.Serif)
private val SECOND_FONTS = brandFonts(version = SECOND, family = FontFamily.Monospace)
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
            connection.deliver(message = screenOf(NEXT_DOCUMENT, revision = SECOND_REVISION, version = SECOND))
            followed = scene.awaitText(text = NEXT_TEXT)
        }

        // Assert
        assertTrue(actual = followed, message = "The conversation did not go on after the version changed")
        val changes = connection.messagesAfterIntroduction().filterIsInstance<ConsumerMessage.FontVersionChanged>()
        assertEquals(expected = listOf(ConsumerMessage.FontVersionChanged(fontVersion = SECOND)), actual = changes)
    }
}

private fun brandFonts(version: FontBundleVersion, family: FontFamily) =
    AppFonts(version = version, families = persistentMapOf(BRAND to family))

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
    connection.deliver(message = screenOf(document, revision = FIRST_REVISION, version = FIRST))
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
