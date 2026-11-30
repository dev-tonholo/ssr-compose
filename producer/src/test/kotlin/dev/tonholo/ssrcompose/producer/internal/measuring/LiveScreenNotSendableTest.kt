package dev.tonholo.ssrcompose.producer.internal.measuring

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.unit.dp
import app.cash.turbine.test
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.producer.ConsumerComponent
import dev.tonholo.ssrcompose.producer.testing.component
import dev.tonholo.ssrcompose.producer.testing.sent
import dev.tonholo.ssrcompose.producer.testing.testLiveScreen
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlinx.coroutines.test.runTest

private const val CARD = "Card"
private const val WIDTH_DP = 120f
private const val HEIGHT_DP = 40f
private const val IMAGE_SIDE_DP = 1
private val CATALOG = CatalogVersion(value = "1.0.0")

class LiveScreenNotSendableTest {
    @Test
    fun `given a measured screen that became not sendable, when it is sendable again unchanged, then it is not pending`() =
        runTest {
            // Arrange
            var showImage by mutableStateOf(value = false)
            val screen = testLiveScreen { CardAndMaybeAnImage(showImage = showImage) }

            screen.frames().test {
                val first = awaitItem()
                val report = Measurement(id = first.component(name = CARD).id, width = WIDTH_DP, height = HEIGHT_DP)
                screen.measured(revision = first.sent().revision, components = listOf(report))
                awaitItem()
                showImage = true
                awaitItem()

                // Act
                showImage = false
                val again = awaitItem()

                // Assert
                assertFalse(actual = again.sent().pending)
            }
        }

    @Test
    fun `given a pending screen back from not sendable, when the revision sent before is reported, then it applies`() =
        runTest {
            // Arrange
            var showImage by mutableStateOf(value = false)
            val screen = testLiveScreen { CardAndMaybeAnImage(showImage = showImage) }

            screen.frames().test {
                val first = awaitItem()
                showImage = true
                awaitItem()
                showImage = false
                awaitItem()
                val report = Measurement(id = first.component(name = CARD).id, width = WIDTH_DP, height = HEIGHT_DP)

                // Act
                screen.measured(revision = first.sent().revision, components = listOf(report))
                val settled = awaitItem()

                // Assert
                assertFalse(actual = settled.sent().pending)
            }
        }

    @Composable
    private fun CardAndMaybeAnImage(showImage: Boolean) {
        ConsumerComponent(catalogVersion = CATALOG, name = CARD)
        if (showImage) {
            Image(
                painter = ColorPainter(color = Color.Red),
                contentDescription = null,
                modifier = Modifier.size(size = IMAGE_SIDE_DP.dp),
            )
        }
    }
}
