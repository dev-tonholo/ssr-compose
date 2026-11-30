package dev.tonholo.ssrcompose.producer.internal.measuring

import app.cash.turbine.test
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import dev.tonholo.ssrcompose.producer.testing.FakeFrameTimeSource
import dev.tonholo.ssrcompose.producer.testing.sent
import dev.tonholo.ssrcompose.producer.testing.testLiveScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

private const val CARD = "Card"
private const val ABSENT_ID = -1
private const val WIDTH_DP = 120f
private const val HEIGHT_DP = 40f
private const val NO_RENDER = 0
private val CATALOG = CatalogVersion(value = "1.0.0")

@OptIn(ExperimentalCoroutinesApi::class)
class LiveScreenRenderCostTest {
    @Test
    fun `given an idle screen, when a report names only an unknown id, then it renders no frame`() = runTest {
        // Arrange
        val clock = FakeFrameTimeSource()
        val screen = testLiveScreen(frameTime = clock) {
            ConsumerComponent(catalogVersion = CATALOG, name = CARD)
        }

        screen.frames().test {
            val first = awaitItem()
            advanceUntilIdle()
            val rendersBefore = clock.reads

            // Act
            screen.measured(
                revision = first.sent().revision,
                components = listOf(Measurement(id = ABSENT_ID, width = WIDTH_DP, height = HEIGHT_DP)),
            )
            advanceUntilIdle()

            // Assert
            assertEquals(expected = NO_RENDER, actual = clock.reads - rendersBefore)
        }
    }
}
