package dev.tonholo.ssrcompose.producer.internal.measuring

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.cash.turbine.test
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import dev.tonholo.ssrcompose.producer.internal.ScreenFrame
import dev.tonholo.ssrcompose.producer.testing.FakeFrameTimeSource
import dev.tonholo.ssrcompose.producer.testing.LiveScreenTestOptions
import dev.tonholo.ssrcompose.producer.testing.ShownText
import dev.tonholo.ssrcompose.producer.testing.component
import dev.tonholo.ssrcompose.producer.testing.reportOf
import dev.tonholo.ssrcompose.producer.testing.sent
import dev.tonholo.ssrcompose.producer.testing.testLiveScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

private const val CARD = "Card"
private const val BADGE = "Badge"
private const val FIRST_TEXT = "Before"
private const val SECOND_TEXT = "After"
private const val ONE_LAYOUT = 1
private const val CARD_WIDTH_DP = 120f
private const val CARD_HEIGHT_DP = 40f
private val CATALOG = CatalogVersion(value = "1.0.0")

@OptIn(ExperimentalCoroutinesApi::class)
class LiveScreenReportTest {
    @Test
    fun `given a pending screen, when its component is reported, then it is sent again at that size, not pending`() =
        runTest {
            // Arrange
            val screen = testLiveScreen { ConsumerComponent(catalogVersion = CATALOG, name = CARD) }

            screen.frames().test {
                val first = awaitItem()
                val report = first.cardReport(name = CARD)

                // Act
                screen.measured(revision = first.sent().revision, components = listOf(report))
                val second = awaitItem()

                // Assert
                val card = second.component(name = CARD)
                assertEquals(expected = CARD_WIDTH_DP to CARD_HEIGHT_DP, actual = card.width to card.height)
                assertTrue(actual = card.measured)
                assertFalse(actual = second.sent().pending)
                assertEquals(expected = first.sent().revision + 1, actual = second.sent().revision)
            }
        }

    @Test
    fun `given reports that name two revisions, when both come before a render, then the screen is laid out once`() =
        runTest {
            // Arrange
            var text by mutableStateOf(value = FIRST_TEXT)
            val clock = FakeFrameTimeSource()
            val screen = testLiveScreen(options = LiveScreenTestOptions(frameTime = clock)) {
                Box {
                    ConsumerComponent(catalogVersion = CATALOG, name = CARD)
                    ConsumerComponent(catalogVersion = CATALOG, name = BADGE)
                    ShownText(text = text)
                }
            }

            screen.frames().test {
                val first = awaitItem()
                text = SECOND_TEXT
                val second = awaitItem()
                advanceUntilIdle()
                val rendersBefore = clock.reads

                // Act
                screen.measured(
                    revision = first.sent().revision,
                    components = listOf(first.cardReport(name = CARD)),
                )
                screen.measured(
                    revision = second.sent().revision,
                    components = listOf(second.cardReport(name = BADGE)),
                )
                advanceUntilIdle()

                // Assert
                assertEquals(expected = ONE_LAYOUT, actual = clock.reads - rendersBefore)
                assertFalse(actual = expectMostRecentItem().sent().pending)
            }
        }

    private fun ScreenFrame.cardReport(name: String): Measurement =
        reportOf(name = name, width = CARD_WIDTH_DP, height = CARD_HEIGHT_DP)
}
