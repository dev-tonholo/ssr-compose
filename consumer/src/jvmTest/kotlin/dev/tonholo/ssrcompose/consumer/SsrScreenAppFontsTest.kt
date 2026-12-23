package dev.tonholo.ssrcompose.consumer

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.text.font.FontFamily
import dev.tonholo.ssrcompose.consumer.internal.session.ACCEPTED
import dev.tonholo.ssrcompose.consumer.internal.session.FakeConnection
import dev.tonholo.ssrcompose.consumer.internal.session.SCREEN
import dev.tonholo.ssrcompose.consumer.testing.awaitText
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.familyOf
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
import kotlin.test.assertTrue
import kotlinx.collections.immutable.persistentMapOf

private const val BRAND = "brand"
private const val REVISION = 1L
private const val BRAND_TEXT = "Set in the brand family"
private const val TEXT_TRACE = "dev.tonholo.ssrcompose.consumer.internal.document.DocumentText"
private const val TEXT_ID = 2
private const val TEXT_WIDTH_DP = 300f
private const val TEXT_HEIGHT_DP = 24f
private val VERSION = FontBundleVersion(value = "1")
private val BRAND_DOCUMENT = brandDocument(text = BRAND_TEXT)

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
}

private fun brandFonts(family: FontFamily) =
    AppFonts(version = VERSION, families = persistentMapOf(BRAND to family))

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
    ProducerMessage.Screen(
        screen = SCREEN,
        revision = revision,
        pending = false,
        fontVersion = VERSION,
        content = document,
    )

private fun connectionShowing(document: ScreenDocument) = FakeConnection().also { connection ->
    connection.deliver(message = ACCEPTED)
    connection.deliver(message = screenOf(document = document, revision = REVISION))
}
