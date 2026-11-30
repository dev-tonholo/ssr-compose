package dev.tonholo.ssrcompose.producer.internal

import app.cash.turbine.test
import dev.tonholo.ssrcompose.producer.internal.hole.HoleLayout
import dev.tonholo.ssrcompose.producer.testing.OTHER_CATALOG
import dev.tonholo.ssrcompose.producer.testing.testLiveScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest

private const val BADGE_NAME = "Badge"

class LiveScreenGuardTest {
    @Test
    fun `given a screen with another catalog's component, when collected, then the frame names it and its version`() =
        runTest {
            // Arrange
            val screen = testLiveScreen { HoleLayout(catalogVersion = OTHER_CATALOG, name = BADGE_NAME) }

            screen.frames().test {
                // Act
                val frame = awaitItem()

                // Assert
                assertEquals(
                    expected = ScreenFrame.OtherCatalog(component = BADGE_NAME, bridge = OTHER_CATALOG),
                    actual = frame,
                )
            }
        }
}
