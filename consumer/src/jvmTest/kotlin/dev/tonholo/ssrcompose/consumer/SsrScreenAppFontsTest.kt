package dev.tonholo.ssrcompose.consumer

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontFamily
import dev.tonholo.ssrcompose.consumer.internal.session.ACCEPTED
import dev.tonholo.ssrcompose.consumer.internal.session.FakeConnection
import dev.tonholo.ssrcompose.consumer.internal.session.SCREEN
import dev.tonholo.ssrcompose.consumer.testing.awaitText
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.plainStyle
import dev.tonholo.ssrcompose.consumer.testing.renderUntil
import dev.tonholo.ssrcompose.consumer.testing.runSsrScreen
import dev.tonholo.ssrcompose.consumer.testing.withTraceCount
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.ScreenDocument
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.collections.immutable.persistentMapOf

private const val BRAND = "brand"
private const val REVISION = 1L
private const val BRAND_TEXT = "Set in the brand family"
private const val NEXT_TEXT = "Sent after the fonts changed"
private const val NEXT_REVISION = 2L
private const val TEXT_TRACE = "dev.tonholo.ssrcompose.consumer.internal.document.DocumentText"
private const val TEXT_ID = 2
private const val TEXT_WIDTH_DP = 300f
private const val TEXT_HEIGHT_DP = 24f
private val BRAND_DOCUMENT = brandDocument(text = BRAND_TEXT)
private val NEXT_DOCUMENT = brandDocument(text = NEXT_TEXT)

class SsrScreenAppFontsTest {
    @Test
    fun `given an app family, when a text names it, then it is drawn with it`() {
        // Arrange
        val connection = connectionShowing(document = BRAND_DOCUMENT)
        var drawn: FontFamily? = null

        // Act
        runSsrScreen(connection = connection, fonts = { brandFonts(FontFamily.Serif) }) { scene ->
            scene.awaitText(text = BRAND_TEXT)
            drawn = scene.familyOf(text = BRAND_TEXT)
        }

        // Assert
        assertEquals(expected = FontFamily.Serif, actual = drawn)
    }

    @Test
    fun `given a shown text, when the app passes new fonts, then it is drawn with the new family`() {
        // Arrange
        val connection = connectionShowing(document = BRAND_DOCUMENT)
        val family = mutableStateOf<FontFamily>(value = FontFamily.Serif)
        var redrawn = false

        // Act
        runSsrScreen(connection = connection, fonts = { brandFonts(family.value) }) { scene ->
            scene.awaitText(text = BRAND_TEXT)
            family.value = FontFamily.Monospace
            redrawn = scene.renderUntil { scene.familyOf(text = BRAND_TEXT) == FontFamily.Monospace }
        }

        // Assert
        assertTrue(actual = redrawn, message = "The text never changed to the new family")
    }

    @Test
    fun `given new fonts, when the caller recomposes, then the session does not restart`() {
        // Arrange
        val connection = connectionShowing(document = BRAND_DOCUMENT)
        val family = mutableStateOf<FontFamily>(value = FontFamily.Serif)
        var followed = false

        // Act
        runSsrScreen(connection = connection, fonts = { brandFonts(family.value) }) { scene ->
            scene.awaitText(text = BRAND_TEXT)
            family.value = FontFamily.Monospace
            scene.renderUntil { scene.familyOf(text = BRAND_TEXT) == FontFamily.Monospace }
            connection.deliver(message = screenOf(document = NEXT_DOCUMENT, revision = NEXT_REVISION))
            followed = scene.awaitText(text = NEXT_TEXT)
        }

        // Assert
        assertTrue(actual = followed, message = "The conversation did not go on after the fonts changed")
    }

    @Test
    fun `given equal fonts built again, when the caller recomposes, then no text recomposes`() {
        // Arrange
        val connection = connectionShowing(document = BRAND_DOCUMENT)
        val tick = mutableStateOf(value = 0)
        var builds = 0
        var rebuilds = 0
        var textBodies = 0

        // Act
        withTraceCount(matches = { info -> info.startsWith(prefix = TEXT_TRACE) }) { work ->
            val fonts = { tick.value.let { brandFonts(FontFamily.Serif).also { builds++ } } }
            runSsrScreen(connection = connection, fonts = { fonts() }) { scene ->
                scene.awaitText(text = BRAND_TEXT)
                val before = builds
                work.reset()
                tick.value++
                scene.renderUntil { builds > before }
                scene.render().close()
                rebuilds = builds - before
                textBodies = work.value
            }
        }

        // Assert
        assertTrue(actual = rebuilds > 0, message = "The fonts were never built again")
        assertEquals(expected = 0, actual = textBodies)
    }

    @Test
    fun `given fonts passed to SsrScreen, when the app is introduced, then the introduction has no font version`() {
        // Arrange
        val connection = connectionShowing(document = BRAND_DOCUMENT)

        // Act
        runSsrScreen(connection = connection, fonts = { brandFonts(FontFamily.Serif) }) { scene ->
            scene.awaitText(text = BRAND_TEXT)
        }

        // Assert
        assertNull(actual = connection.introduction().fontVersion)
    }
}

private fun brandFonts(family: FontFamily) =
    AppFonts(version = FontBundleVersion(value = "1"), families = persistentMapOf(BRAND to family))

private fun brandDocument(text: String) = documentOf(
    DocumentNode.Text(
        id = TEXT_ID,
        x = 0f,
        y = 0f,
        width = TEXT_WIDTH_DP,
        height = TEXT_HEIGHT_DP,
        text = text,
        style = plainStyle(family = BRAND),
    ),
)

private fun screenOf(document: ScreenDocument, revision: Long) =
    ProducerMessage.Screen(screen = SCREEN, revision = revision, pending = false, content = document)

private fun connectionShowing(document: ScreenDocument) = FakeConnection().also { connection ->
    connection.deliver(message = ACCEPTED)
    connection.deliver(message = screenOf(document = document, revision = REVISION))
}

/** The family the shown [text] was laid out with, or null while it is not shown. */
private fun ImageComposeScene.familyOf(text: String): FontFamily? {
    val results = mutableListOf<TextLayoutResult>()
    semanticsOwners.forEach { owner -> owner.rootSemanticsNode.layOut(text = text, into = results) }
    return results.lastOrNull()?.layoutInput?.style?.fontFamily
}

private fun SemanticsNode.layOut(text: String, into: MutableList<TextLayoutResult>) {
    config.getOrNull(key = SemanticsActions.GetTextLayoutResult)?.action?.invoke(into)
    into.removeAll { result -> result.layoutInput.text.text != text }
    children.forEach { child -> child.layOut(text = text, into = into) }
}
