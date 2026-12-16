package dev.tonholo.ssrcompose.producer.internal.measuring

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.cash.turbine.test
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.producer.ConsumerComponent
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
private const val LABEL_KEY = "label"
private const val FIRST_LABEL = "Pay"
private const val SECOND_LABEL = "Pay now"
private const val FIRST_TEXT = "Before"
private const val SECOND_TEXT = "After"
private const val LATE_WIDTH_DP = 120f
private const val LATE_HEIGHT_DP = 40f
private const val FRESH_WIDTH_DP = 200f
private const val FRESH_HEIGHT_DP = 60f
private val CATALOG = CatalogVersion(value = "1.0.0")

@OptIn(ExperimentalCoroutinesApi::class)
class LiveScreenStaleReportTest {
    @Test
    fun `given a frame that changed a component's values, when a report for the one before arrives, then it is ignored`() =
        runTest {
            // Arrange
            var label by mutableStateOf(value = FIRST_LABEL)
            val screen = testLiveScreen {
                ConsumerComponent(
                    catalogVersion = CATALOG,
                    name = CARD,
                    values = mapOf(LABEL_KEY to DataValue.Text(value = label)),
                )
            }

            screen.frames().test {
                val first = awaitItem()
                label = SECOND_LABEL
                val second = awaitItem()

                // Act
                screen.measured(
                    revision = first.sent().revision,
                    components = listOf(
                        first.reportOf(name = CARD, width = LATE_WIDTH_DP, height = LATE_HEIGHT_DP),
                    ),
                )
                advanceUntilIdle()
                screen.measured(
                    revision = second.sent().revision,
                    components = listOf(
                        second.reportOf(name = CARD, width = FRESH_WIDTH_DP, height = FRESH_HEIGHT_DP),
                    ),
                )
                val third = awaitItem()

                // Assert
                val card = third.component(name = CARD)
                assertEquals(expected = FRESH_WIDTH_DP to FRESH_HEIGHT_DP, actual = card.width to card.height)
                assertFalse(actual = third.sent().pending)
            }
        }

    @Test
    fun `given an ignored stale report, when a server text change forces a frame, then the component is unmeasured`() =
        runTest {
            // Arrange
            var label by mutableStateOf(value = FIRST_LABEL)
            var text by mutableStateOf(value = FIRST_TEXT)
            val screen = testLiveScreen {
                Box {
                    ConsumerComponent(
                        catalogVersion = CATALOG,
                        name = CARD,
                        values = mapOf(LABEL_KEY to DataValue.Text(value = label)),
                    )
                    ShownText(text = text)
                }
            }

            screen.frames().test {
                val first = awaitItem()
                label = SECOND_LABEL
                awaitItem()
                screen.measured(
                    revision = first.sent().revision,
                    components = listOf(
                        first.reportOf(name = CARD, width = LATE_WIDTH_DP, height = LATE_HEIGHT_DP),
                    ),
                )
                advanceUntilIdle()

                // Act
                text = SECOND_TEXT
                val forced = awaitItem()

                // Assert
                assertTrue(actual = forced.sent().pending)
                assertFalse(actual = forced.component(name = CARD).measured)
            }
        }

    @Test
    fun `given a frame that changed only a server text, when a report for the one before arrives, then it applies`() =
        runTest {
            // Arrange
            var text by mutableStateOf(value = FIRST_TEXT)
            val screen = testLiveScreen {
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
                    components = listOf(
                        first.reportOf(name = CARD, width = LATE_WIDTH_DP, height = LATE_HEIGHT_DP),
                    ),
                )
                val third = awaitItem()

                // Assert
                val card = third.component(name = CARD)
                assertEquals(expected = LATE_WIDTH_DP to LATE_HEIGHT_DP, actual = card.width to card.height)
                assertFalse(actual = third.sent().pending)
            }
        }

    @Test
    fun `given a changed component the device measures the same, when that size is reported, then it is settled`() =
        runTest {
            // Arrange
            var label by mutableStateOf(value = FIRST_LABEL)
            val screen = testLiveScreen {
                ConsumerComponent(
                    catalogVersion = CATALOG,
                    name = CARD,
                    values = mapOf(LABEL_KEY to DataValue.Text(value = label)),
                )
            }

            screen.frames().test {
                val first = awaitItem()
                val report = first.reportOf(name = CARD, width = LATE_WIDTH_DP, height = LATE_HEIGHT_DP)
                screen.measured(revision = first.sent().revision, components = listOf(report))
                awaitItem()
                label = SECOND_LABEL
                val changed = awaitItem()

                // Act
                screen.measured(revision = changed.sent().revision, components = listOf(report))
                screen.applied(revision = changed.sent().revision, shown = false)
                val settled = awaitItem()

                // Assert
                assertTrue(actual = changed.sent().pending)
                assertFalse(actual = settled.sent().pending)
                assertTrue(actual = settled.component(name = CARD).measured)
            }
        }
}
