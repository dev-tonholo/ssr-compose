package dev.tonholo.ssrcompose.contracttests

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import dev.tonholo.ssrcompose.consumer.AppFonts
import dev.tonholo.ssrcompose.consumer.ScreenProblem
import dev.tonholo.ssrcompose.consumer.internal.session.ConsumerSession
import dev.tonholo.ssrcompose.consumer.internal.session.SessionState
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.handshake.RefusalKind
import dev.tonholo.ssrcompose.producer.LocalConsumer
import dev.tonholo.ssrcompose.producer.Producer
import dev.tonholo.ssrcompose.producer.ProducerBuilder
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

private const val BRAND = "brand"
private const val TEXT = "Brand text"
private const val TEXT_SP = 16
private const val REGULAR = 400
private const val FIRST_FILE = "/fonts/ttf/Roboto/Roboto-Regular.ttf"
private const val SECOND_FILE = "/fonts/ttf/Roboto/Roboto-Bold.ttf"
private val FIRST = appFonts(version = "1")
private val SECOND = appFonts(version = "2")
private val NOT_HELD = appFonts(version = "3")

class FontVersionContractTest {
    @Test
    fun `given an app with a held font version, when it opens a screen, then the screen is for its fonts`() = runTest {
        // Arrange
        val producer = brandProducer()
        withSession(producer = producer, fonts = { FIRST }) { session ->
            // Act
            val shown = session.awaitShown()

            // Assert
            assertEquals(expected = FIRST, actual = shown.fonts)
            assertEquals(expected = BRAND, actual = shown.brandText().style.family)
        }
    }

    @Test
    fun `given an open screen, when the app changes to another held version, then it is laid out with it`() = runTest {
        // Arrange
        val fonts = mutableStateOf(value = FIRST)
        withSession(producer = brandProducer(), fonts = fonts::value) { session ->
            val first = session.awaitShown()
            session.reportHandled(revision = first.revision, shown = true)

            // Act
            fonts.value = SECOND
            Snapshot.sendApplyNotifications()
            val next = session.awaitShownAfter(revision = first.revision)

            // Assert
            assertEquals(expected = SECOND, actual = next.fonts)
            assertNotEquals(illegal = first.brandText().width, actual = next.brandText().width)
        }
    }

    @Test
    fun `given an app with a version that is not held, when it is introduced, then it is refused`() = runTest {
        // Arrange
        val producer = brandProducer()
        withSession(producer = producer, fonts = { NOT_HELD }) { session ->
            // Act
            val problem = session.awaitProblem()

            // Assert
            assertEquals(expected = RefusalKind.FontVersionNotSupported, actual = problem.refusalKind())
        }
    }

    @Test
    fun `given an open screen, when the app changes to a version that is not held, then it is refused`() = runTest {
        // Arrange
        val fonts = mutableStateOf(value = FIRST)
        withSession(producer = brandProducer(), fonts = fonts::value) { session ->
            val first = session.awaitShown()
            session.reportHandled(revision = first.revision, shown = true)

            // Act
            fonts.value = NOT_HELD
            Snapshot.sendApplyNotifications()
            val problem = session.awaitProblem()

            // Assert
            assertEquals(expected = RefusalKind.FontVersionNotSupported, actual = problem.refusalKind())
        }
    }
}

private fun appFonts(version: String) = AppFonts(
    version = FontBundleVersion(value = version),
    families = persistentMapOf(BRAND to FontFamily.Default),
)

private fun brandProducer() = Producer {
    brandFonts(version = FIRST.version, file = FIRST_FILE)
    brandFonts(version = SECOND.version, file = SECOND_FILE)
    catalog(version = CATALOG) {
        screen(name = HOME) {
            val brand = LocalConsumer.current.fonts.family(name = BRAND)
            Column { ScaledBasicText(text = TEXT, style = TextStyle(fontFamily = brand, fontSize = TEXT_SP.sp)) }
        }
    }
}

private fun ProducerBuilder.brandFonts(version: FontBundleVersion, file: String) {
    val resource = checkNotNull(value = AppFonts::class.java.getResourceAsStream(file)) { "$file is not found" }
    val bytes = resource.use { stream -> stream.readBytes() }
    fonts(version = version.value) {
        family(name = BRAND) { font(bytes = bytes, weight = REGULAR) }
    }
}

private fun SessionState.Showing.brandText(): DocumentNode.Text =
    document.root.children.filterIsInstance<DocumentNode.Text>().single()

private suspend fun ConsumerSession.awaitProblem(): ScreenProblem =
    state.filterIsInstance<SessionState.Problem>().first().problem

private fun ScreenProblem.refusalKind(): RefusalKind = assertIs<ScreenProblem.Refused>(value = this).kind
