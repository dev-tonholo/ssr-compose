package dev.tonholo.ssrcompose.producer.internal.measuring

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.cash.turbine.test
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import dev.tonholo.ssrcompose.producer.testing.FakeMeasuringObserver
import dev.tonholo.ssrcompose.producer.testing.LiveScreenTestOptions
import dev.tonholo.ssrcompose.producer.testing.ShownText
import dev.tonholo.ssrcompose.producer.testing.component
import dev.tonholo.ssrcompose.producer.testing.reportOf
import dev.tonholo.ssrcompose.producer.testing.sent
import dev.tonholo.ssrcompose.producer.testing.testLiveScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

private const val CARD = "Card"
private const val SECTION = "Section"
private const val CONTENT_SLOT = "content"
private const val FIRST_TEXT = "Before"
private const val SECOND_TEXT = "After"
private const val ABSENT_ID = -1
private const val WIDTH_DP = 120f
private const val HEIGHT_DP = 40f
private const val SLOT_SIDE_DP = 100f
private val CATALOG = CatalogVersion(value = "1.0.0")

@OptIn(ExperimentalCoroutinesApi::class)
class LiveScreenUnknownComponentTest {
    @Test
    fun `given an unknown id in a report for an older revision, when applied, then the rest applies unreported`() =
        runTest {
            // Arrange
            var text by mutableStateOf(value = FIRST_TEXT)
            val observer = FakeMeasuringObserver()
            val screen = testLiveScreen(options = LiveScreenTestOptions(measuringObserver = observer)) {
                Box {
                    ConsumerComponent(catalogVersion = CATALOG, name = CARD)
                    ShownText(text = text)
                }
            }

            screen.frames().test {
                val first = awaitItem()
                text = SECOND_TEXT
                awaitItem()

                // Act
                screen.measured(
                    revision = first.sent().revision,
                    components = listOf(unknown(), first.reportOf(name = CARD, width = WIDTH_DP, height = HEIGHT_DP)),
                )
                val third = awaitItem()

                // Assert
                assertFalse(actual = third.sent().pending)
                assertEquals(expected = 0, actual = observer.unknownComponents)
            }
        }

    @Test
    fun `given unknown ids in a report for the latest revision, when applied, then they are reported once`() = runTest {
        // Arrange
        val observer = FakeMeasuringObserver()
        val screen = testLiveScreen(options = LiveScreenTestOptions(measuringObserver = observer)) {
            ConsumerComponent(catalogVersion = CATALOG, name = CARD)
        }

        screen.frames().test {
            val first = awaitItem()

            // Act
            screen.measured(
                revision = first.sent().revision,
                components = listOf(unknown(), unknown(id = ABSENT_ID - 1)),
            )
            advanceUntilIdle()

            // Assert
            assertEquals(expected = 1, actual = observer.unknownComponents)
            expectNoEvents()
        }
    }

    @Test
    fun `given a component in a slot with no space, when the latest report names it, then it is unknown`() = runTest {
        // Arrange
        val observer = FakeMeasuringObserver()
        val screen = testLiveScreen(options = LiveScreenTestOptions(measuringObserver = observer)) {
            ConsumerComponent(
                catalogVersion = CATALOG,
                name = SECTION,
                slots = mapOf(CONTENT_SLOT to { ConsumerComponent(catalogVersion = CATALOG, name = CARD) }),
            )
        }
        val shownSlot = mapOf(CONTENT_SLOT to SlotSpace(maxWidth = SLOT_SIDE_DP, maxHeight = SLOT_SIDE_DP))

        screen.frames().test {
            val first = awaitItem()
            screen.measured(
                revision = first.sent().revision,
                components = listOf(
                    first.reportOf(name = SECTION, width = WIDTH_DP, height = HEIGHT_DP, slots = shownSlot),
                ),
            )
            val shown = awaitItem()
            screen.measured(
                revision = shown.sent().revision,
                components = listOf(shown.reportOf(name = SECTION, width = WIDTH_DP, height = HEIGHT_DP)),
            )
            val hidden = awaitItem()

            // Act
            screen.measured(
                revision = hidden.sent().revision,
                components = listOf(shown.reportOf(name = CARD, width = WIDTH_DP, height = HEIGHT_DP)),
            )
            advanceUntilIdle()

            // Assert
            assertEquals(expected = 1, actual = observer.unknownComponents)
            expectNoEvents()
        }
    }

    private fun unknown(id: Int = ABSENT_ID): Measurement = Measurement(id = id, width = WIDTH_DP, height = HEIGHT_DP)
}
