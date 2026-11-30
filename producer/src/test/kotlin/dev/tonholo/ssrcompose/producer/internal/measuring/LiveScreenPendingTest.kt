package dev.tonholo.ssrcompose.producer.internal.measuring

import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.cash.turbine.test
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import dev.tonholo.ssrcompose.producer.testing.ShownText
import dev.tonholo.ssrcompose.producer.testing.component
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
private const val TEXT = "Served by the producer"
private const val SECTION = "Section"
private const val CONTENT_SLOT = "content"
private const val LABEL_KEY = "label"
private const val FIRST_LABEL = "Pay"
private const val SECOND_LABEL = "Pay now"
private const val COMPOSITIONS_AFTER_THE_CHANGE = 2
private val CATALOG = CatalogVersion(value = "1.0.0")

@OptIn(ExperimentalCoroutinesApi::class)
class LiveScreenPendingTest {
    @Test
    fun `given a screen with an app component, when first sent, then it is pending and the component unmeasured`() =
        runTest {
            // Arrange
            val screen = testLiveScreen { ConsumerComponent(catalogVersion = CATALOG, name = CARD) }

            screen.frames().test {
                // Act
                val first = awaitItem()

                // Assert
                assertTrue(actual = first.sent().pending)
                assertFalse(actual = first.component(name = CARD).measured)
            }
        }

    @Test
    fun `given a screen with no app component, when first sent, then it is not pending`() = runTest {
        // Arrange
        val screen = testLiveScreen { ShownText(text = TEXT) }

        screen.frames().test {
            // Act
            val first = awaitItem()

            // Assert
            assertFalse(actual = first.sent().pending)
        }
    }

    @Test
    fun `given a component in a slot with no space, when its values change, then nothing new is sent`() = runTest {
        // Arrange
        var label by mutableStateOf(value = FIRST_LABEL)
        var compositions = 0
        val screen = testLiveScreen {
            ConsumerComponent(
                catalogVersion = CATALOG,
                name = SECTION,
                slots = mapOf(
                    CONTENT_SLOT to {
                        SideEffect { compositions++ }
                        ConsumerComponent(
                            catalogVersion = CATALOG,
                            name = CARD,
                            values = mapOf(LABEL_KEY to DataValue.Text(value = label)),
                        )
                    },
                ),
            )
        }

        screen.frames().test {
            awaitItem()

            // Act
            label = SECOND_LABEL
            advanceUntilIdle()

            // Assert
            assertEquals(expected = COMPOSITIONS_AFTER_THE_CHANGE, actual = compositions)
            expectNoEvents()
        }
    }
}
