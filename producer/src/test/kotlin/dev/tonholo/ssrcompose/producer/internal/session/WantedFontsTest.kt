package dev.tonholo.ssrcompose.producer.internal.session

import dev.tonholo.ssrcompose.core.font.FontBundleVersion
import dev.tonholo.ssrcompose.producer.Consumer
import dev.tonholo.ssrcompose.producer.testing.liveSetup
import dev.tonholo.ssrcompose.producer.testing.testConsumerFonts
import dev.tonholo.ssrcompose.producer.testing.testLiveScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest

class WantedFontsTest {
    @Test
    fun `given an open screen, when the fonts change, then the consumer keeps its fonts until they are applied`() =
        runTest {
            // Arrange
            val consumer = consumerOfVersion1()
            val wanted = WantedFonts(consumer = consumer, initial = consumer.fonts)
            val opened = OpenedScreen(
                name = HOME,
                screen = testLiveScreen {},
                setupFor = { liveSetup() },
                scope = backgroundScope,
            )

            // Act
            wanted.follow(change = FontChange.Switch(fonts = testConsumerFonts(version = "2")), screen = opened)
            val before = consumer.fonts.version
            wanted.apply()
            val after = consumer.fonts.version

            // Assert
            assertEquals(expected = FontBundleVersion(value = "1"), actual = before)
            assertEquals(expected = FontBundleVersion(value = "2"), actual = after)
        }

    private fun consumerOfVersion1(): Consumer {
        val introduction = screenIntroduction()
        return Consumer(
            device = introduction.device,
            app = introduction.app,
            catalogVersion = introduction.catalogVersion,
            fonts = testConsumerFonts(version = "1"),
        )
    }
}
