package dev.tonholo.ssrcompose.producer.internal.session

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.cash.turbine.testIn
import app.cash.turbine.turbineScope
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.message.ProducerMessage
import dev.tonholo.ssrcompose.producer.LocalConsumer
import dev.tonholo.ssrcompose.producer.ProducerEvent
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import dev.tonholo.ssrcompose.producer.internal.font.HeldFonts
import dev.tonholo.ssrcompose.producer.testing.OPEN_SANS_FILE
import dev.tonholo.ssrcompose.producer.testing.ROBOTO_REGULAR_FILE
import dev.tonholo.ssrcompose.producer.testing.TestFace
import dev.tonholo.ssrcompose.producer.testing.testFamily
import dev.tonholo.ssrcompose.producer.testing.testHeldFonts
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

private const val BRAND = "brand"
private const val BODY = "body"
private const val OTHER = "other"
private const val TEXT = "Producer fonts"
private const val TEXT_SIZE_SP = 16
private val VERSION_1 = FontBundleVersion(value = "1")
private val VERSION_2 = FontBundleVersion(value = "2")

class ProducerSessionFontTest {
    @Test
    fun `given a session of version 1, when a bundle family is used, then the text has its name and file's size`() =
        runTest {
            // Arrange
            val screens: @Composable () -> Unit = {
                val fonts = LocalConsumer.current.fonts
                Column {
                    FontText(family = fonts.family(name = BRAND))
                    FontText(family = fonts.family(name = BODY))
                    FontText(family = fonts.default)
                }
            }

            // Act
            val screen = openWith(fontVersion = VERSION_1, content = screens)

            // Assert
            [val brand, val body, val roboto] = screen.texts()
            assertEquals(expected = listOf(BRAND, BODY, null), actual = listOf(brand, body, roboto).map { it.style.family })
            assertEquals(expected = roboto.width, actual = body.width)
            assertNotEquals(illegal = roboto.width, actual = brand.width)
        }

    @Test
    fun `given a session of version 1, when its screen is sent, then the message names version 1`() = runTest {
        // Arrange
        val content: @Composable () -> Unit = { FontText(family = LocalConsumer.current.fonts.default) }

        // Act
        val screen = openWith(fontVersion = VERSION_1, content = content)

        // Assert
        assertEquals(expected = VERSION_1, actual = screen.fontVersion)
    }

    @Test
    fun `given a session of version 2, when its family is used, then the text and message name version 2`() = runTest {
        // Arrange
        val content: @Composable () -> Unit = {
            FontText(family = LocalConsumer.current.fonts.family(name = OTHER), weight = FontWeight.Light)
        }

        // Act
        val screen = openWith(fontVersion = VERSION_2, content = content)

        // Assert
        assertEquals(expected = OTHER, actual = screen.texts().single().style.family)
        assertEquals(expected = VERSION_2, actual = screen.fontVersion)
    }

    @Test
    fun `given two held versions, when a screen uses the other version's family, then it is not sendable`() = runTest {
        // Arrange
        val held = heldFonts()
        val foreign = checkNotNull(held.familiesOf(version = VERSION_2)).getValue(OTHER)

        // Act
        val actual = refusalOf(held = held) {
            Column {
                FontText(family = LocalConsumer.current.fonts.family(name = BRAND))
                FontText(family = foreign)
            }
        }

        // Assert
        val expected = "a text in a font family that is neither the bundled Roboto nor in the session's font bundle"
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given a family with weights 400 and 700, when a text asks for 500, then the reason names the face`() = runTest {
        // Arrange
        val content: @Composable () -> Unit = {
            FontText(family = LocalConsumer.current.fonts.family(name = BRAND), weight = FontWeight.Medium)
        }

        // Act
        val actual = refusalOf(held = heldFonts(), content = content)

        // Assert
        val expected = "a text in a weight or italic that its font family has no file for: $BRAND, weight 500"
        assertEquals(expected = expected, actual = actual)
    }

    @Test
    fun `given an app with no font version, when its screen is sent, then it names none and uses Roboto`() = runTest {
        // Arrange
        val content: @Composable () -> Unit = { FontText(family = LocalConsumer.current.fonts.default) }

        // Act
        val screen = openWith(fontVersion = null, content = content)

        // Assert
        assertNull(actual = screen.fontVersion)
        assertNull(actual = screen.texts().single().style.family)
    }

    private suspend fun TestScope.openWith(
        fontVersion: FontBundleVersion?,
        content: @Composable () -> Unit,
    ): ProducerMessage.Screen {
        val producer = screenProducer(
            HOME to content,
            fontVersions = setOf(VERSION_1, VERSION_2),
            environment = screenEnvironment(heldFonts = heldFonts()),
        )
        var screen: ProducerMessage.Screen? = null
        val introduction = screenIntroduction().copy(fontVersion = fontVersion)
        withClient(producer = producer, introduction = introduction) { client ->
            screen = client.open(screen = HOME)
        }
        return checkNotNull(screen)
    }

    private suspend fun TestScope.refusalOf(held: HeldFonts, content: @Composable () -> Unit): String {
        val producer = screenProducer(
            HOME to content,
            fontVersions = setOf(VERSION_1),
            environment = screenEnvironment(heldFonts = held),
        )
        var reason: String? = null
        turbineScope {
            val events = producer.events.testIn(scope = backgroundScope)
            withClient(producer = producer, introduction = screenIntroduction().copy(fontVersion = VERSION_1)) {
                it.request(screen = HOME)
                assertUnavailable(actual = it.awaitReply())
                reason = assertIs<ProducerEvent.ScreenNotSendable>(value = events.awaitItem()).reason
            }
            events.cancel()
        }
        return checkNotNull(reason)
    }

    private fun heldFonts(): HeldFonts = testHeldFonts(
        versions = mapOf(
            VERSION_1.value to mapOf(
                BRAND to testFamily(
                    TestFace(file = OPEN_SANS_FILE),
                    TestFace(file = OPEN_SANS_FILE, weight = FontWeight.Bold),
                ),
                BODY to testFamily(TestFace(file = ROBOTO_REGULAR_FILE)),
            ),
            VERSION_2.value to mapOf(
                OTHER to testFamily(TestFace(file = OPEN_SANS_FILE, weight = FontWeight.Light)),
            ),
        ),
        files = listOf(OPEN_SANS_FILE, ROBOTO_REGULAR_FILE),
    )
}

private fun ProducerMessage.Screen.texts(): List<DocumentNode.Text> {
    val nodes = content.root.children
    return nodes.map { node -> assertIs<DocumentNode.Text>(value = node) }
}

@Composable
private fun FontText(family: FontFamily, modifier: Modifier = Modifier, weight: FontWeight = FontWeight.Normal) {
    ScaledBasicText(
        modifier = modifier,
        text = TEXT,
        style = TextStyle(fontFamily = family, fontSize = TEXT_SIZE_SP.sp, fontWeight = weight),
    )
}
