package dev.tonholo.ssrcompose.producer.internal

import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextStyle
import app.cash.turbine.test
import dev.tonholo.ssrcompose.core.handshake.AppIdentity
import dev.tonholo.ssrcompose.producer.Consumer
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import dev.tonholo.ssrcompose.producer.internal.reader.NotSendableReason
import dev.tonholo.ssrcompose.producer.testing.LiveScreenTestOptions
import dev.tonholo.ssrcompose.producer.testing.OPEN_SANS_FILE
import dev.tonholo.ssrcompose.producer.testing.ROBOTO_REGULAR_FILE
import dev.tonholo.ssrcompose.producer.testing.SESSION_CATALOG
import dev.tonholo.ssrcompose.producer.testing.TestFace
import dev.tonholo.ssrcompose.producer.testing.testConsumerFonts
import dev.tonholo.ssrcompose.producer.testing.testDevice
import dev.tonholo.ssrcompose.producer.testing.testFamily
import dev.tonholo.ssrcompose.producer.testing.testLiveScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.test.runTest

private const val TEXT = "text"
private const val BRAND = "brand"
private const val OTHER = "other"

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
                consumer.fonts = testConsumerFonts(version = "2", OTHER to testFamily(TestFace(file = ROBOTO_REGULAR_FILE)))
                val actual = awaitItem()

                // Assert
                val expected = ScreenFrame.NotSendable(reason = NotSendableReason.UnknownFontFamily)
                assertEquals(expected = expected, actual = actual)
            }
        }

    private fun consumerOfVersion1(): Consumer = Consumer(
        device = testDevice(),
        app = AppIdentity(version = "1.0.0", variant = "debug"),
        catalogVersion = SESSION_CATALOG,
        fonts = testConsumerFonts(version = "1", BRAND to testFamily(TestFace(file = OPEN_SANS_FILE))),
    )
}
