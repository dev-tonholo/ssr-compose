package dev.tonholo.ssrcompose.producer.internal

import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextStyle
import app.cash.turbine.test
import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.core.handshake.AppIdentity
import dev.tonholo.ssrcompose.producer.Consumer
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import dev.tonholo.ssrcompose.producer.internal.reader.NotSendableReason
import dev.tonholo.ssrcompose.producer.testing.LiveScreenTestOptions
import dev.tonholo.ssrcompose.producer.testing.OPEN_SANS_FILE
import dev.tonholo.ssrcompose.producer.testing.ROBOTO_REGULAR_FILE
import dev.tonholo.ssrcompose.producer.testing.SESSION_CATALOG
import dev.tonholo.ssrcompose.producer.testing.TestFace
import dev.tonholo.ssrcompose.producer.testing.robotoStyle
import dev.tonholo.ssrcompose.producer.testing.testConsumerFonts
import dev.tonholo.ssrcompose.producer.testing.testDevice
import dev.tonholo.ssrcompose.producer.testing.testFamily
import dev.tonholo.ssrcompose.producer.testing.testLiveScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

private const val TEXT = "text"
private const val BRAND = "brand"
private const val OTHER = "other"
private const val TEXT_SIZE_SP = 14
private const val FIRST_VERSION = "1"
private const val SECOND_VERSION = "2"
private val APP = AppIdentity(version = "1.0.0", variant = "debug")

class LiveScreenFontsTest {
    @Test
    fun `given a kept family of version 1, when the fonts lose it, then the text is refused as an unknown family`() =
        runTest {
            // Arrange
            val consumer = consumerOfVersion1()
            val screen = testLiveScreen(options = LiveScreenTestOptions(fonts = { consumer.fonts })) {
                val family = remember { consumer.fonts.family(name = BRAND) }
                ScaledBasicText(text = TEXT, style = TextStyle(fontFamily = family))
            }

            screen.frames().test {
                assertIs<ScreenFrame.Sent>(value = awaitItem())

                // Act
                val otherFamily = testFamily(TestFace(file = ROBOTO_REGULAR_FILE))
                consumer.fonts = testConsumerFonts(version = SECOND_VERSION, OTHER to otherFamily)
                val actual = awaitItem()

                // Assert
                val expected = ScreenFrame.NotSendable(reason = NotSendableReason.UnknownFontFamily)
                assertEquals(expected = expected, actual = actual)
            }
        }

    @Test
    fun `given an unchanged document, when the fonts change to another version, then a new revision names it`() =
        runTest {
            // Arrange
            val consumer = consumerOfVersion1()
            val screen = testLiveScreen(options = LiveScreenTestOptions(fonts = { consumer.fonts })) {
                ScaledBasicText(text = TEXT, style = robotoStyle(sizeSp = TEXT_SIZE_SP))
            }

            screen.frames().test {
                val first = assertIs<ScreenFrame.Sent>(value = awaitItem())

                // Act
                consumer.fonts = testConsumerFonts(version = SECOND_VERSION)
                val actual = assertIs<ScreenFrame.Sent>(value = awaitItem())

                // Assert
                val expected = listOf(FIRST_VERSION, SECOND_VERSION).map(::FontBundleVersion)
                assertEquals(expected = expected, actual = listOf(first.fontVersion, actual.fontVersion))
                assertTrue(actual = actual.revision > first.revision)
            }
        }

    private fun consumerOfVersion1(): Consumer = Consumer(
        device = testDevice(),
        app = APP,
        catalogVersion = SESSION_CATALOG,
        fonts = testConsumerFonts(version = FIRST_VERSION, BRAND to testFamily(TestFace(file = OPEN_SANS_FILE))),
    )
}
