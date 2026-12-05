package dev.tonholo.ssrcompose.producer

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.TextStyle
import dev.tonholo.ssrcompose.core.handshake.AppIdentity
import dev.tonholo.ssrcompose.producer.internal.reader.ScreenRead
import dev.tonholo.ssrcompose.producer.testing.SESSION_CATALOG
import dev.tonholo.ssrcompose.producer.testing.readSceneOf
import dev.tonholo.ssrcompose.producer.testing.testDevice
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

private const val SAMPLE_TEXT = "Server text"
private const val BRAND_FAMILY = "brand"
private const val DEFAULT_FAMILY_NAME = "default"
private const val APP_VERSION = "1.0.0"
private const val APP_VARIANT = "debug"
private const val APP_FLAVOR = "free"

class ConsumerFontsTest {
    @Test
    fun `given LocalConsumer provided, when text uses fonts default family, then it is read with no family problem`() {
        // Arrange
        val consumer = testConsumer()

        // Act
        val actual = readSceneOf {
            CompositionLocalProvider(LocalConsumer provides consumer) {
                ScaledBasicText(
                    text = SAMPLE_TEXT,
                    style = TextStyle(fontFamily = LocalConsumer.current.fonts.default),
                )
            }
        }

        // Assert
        assertIs<ScreenRead.Document>(value = actual)
    }

    @Test
    fun `given no font bundle held, when a named family is requested, then it fails naming the family`() {
        // Arrange
        val consumer = testConsumer()

        // Act
        val failure = assertFailsWith<IllegalStateException> {
            consumer.fonts.family(name = BRAND_FAMILY)
        }

        // Assert
        assertTrue(actual = BRAND_FAMILY in failure.message.orEmpty(), message = failure.message)
    }

    @Test
    fun `given no font bundle held, when default is requested by name, then it fails naming the family`() {
        // Arrange
        val consumer = testConsumer()

        // Act
        val failure = assertFailsWith<IllegalStateException> {
            consumer.fonts.family(name = DEFAULT_FAMILY_NAME)
        }

        // Assert
        assertTrue(actual = DEFAULT_FAMILY_NAME in failure.message.orEmpty(), message = failure.message)
    }

    private fun testConsumer(): Consumer = Consumer(
        device = testDevice(),
        app = AppIdentity(version = APP_VERSION, variant = APP_VARIANT, flavor = APP_FLAVOR),
        catalogVersion = SESSION_CATALOG,
    )
}
