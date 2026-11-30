package dev.tonholo.ssrcompose.producer.internal

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.cash.turbine.test
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.producer.internal.hole.HoleLayout
import dev.tonholo.ssrcompose.producer.internal.reader.NotSendableReason
import dev.tonholo.ssrcompose.producer.testing.OTHER_CATALOG
import dev.tonholo.ssrcompose.producer.testing.SESSION_CATALOG
import dev.tonholo.ssrcompose.producer.testing.testLiveScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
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

    @Test
    fun `given a refused intrinsic width Column, when a state change drops the modifier, then the screen is sent`() =
        runTest {
            // Arrange
            var asksIntrinsicSize by mutableStateOf(value = true)
            val screen = testLiveScreen {
                Column(
                    modifier = if (asksIntrinsicSize) Modifier.width(intrinsicSize = IntrinsicSize.Max) else Modifier,
                ) {
                    HoleLayout(catalogVersion = SESSION_CATALOG, name = BADGE_NAME)
                }
            }

            screen.frames().test {
                val refused = awaitItem()

                // Act
                asksIntrinsicSize = false
                val next = awaitItem()

                // Assert
                assertEquals(
                    expected = ScreenFrame.NotSendable(reason = NotSendableReason.ComponentIntrinsicSize),
                    actual = refused,
                )
                val sent = assertIs<ScreenFrame.Sent>(value = next)
                val component = assertIs<DocumentNode.Component>(value = sent.document.root.children.single())
                assertEquals(expected = BADGE_NAME, actual = component.name)
            }
        }
}
