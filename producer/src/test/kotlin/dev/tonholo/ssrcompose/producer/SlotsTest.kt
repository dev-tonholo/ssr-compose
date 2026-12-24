package dev.tonholo.ssrcompose.producer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.turbine.test
import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.SlotSpace
import dev.tonholo.ssrcompose.producer.internal.LiveScreen
import dev.tonholo.ssrcompose.producer.internal.ScreenFrame
import dev.tonholo.ssrcompose.producer.testing.SESSION_CATALOG
import dev.tonholo.ssrcompose.producer.testing.component
import dev.tonholo.ssrcompose.producer.testing.reportOf
import dev.tonholo.ssrcompose.producer.testing.robotoStyle
import dev.tonholo.ssrcompose.producer.testing.sent
import dev.tonholo.ssrcompose.producer.testing.testLiveScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

private const val SECTION = "Section"
private const val CONTENT_SLOT = "content"
private const val SECTION_WIDTH_DP = 300f
private const val FIRST_SECTION_HEIGHT_DP = 100f
private const val SECOND_SECTION_HEIGHT_DP = 120f
private const val CONTENT_WIDTH_DP = 200
private const val CONTENT_HEIGHT_DP = 40
private const val TEXT_SIZE_SP = 14
private const val TEXT_BEFORE = "Before"
private const val TEXT_AFTER = "After"

class SlotsTest {
    @Test
    fun `given text in a slot reading state, when the state changes, then a new screen holds the new text`() = runTest {
        // Arrange
        var text by mutableStateOf(TEXT_BEFORE)
        val screen = testLiveScreen { SectionWithText(text = { text }) }

        screen.frames().test {
            screen.reportSection(frame = awaitItem(), height = FIRST_SECTION_HEIGHT_DP)
            screen.reportSection(frame = awaitItem(), height = SECOND_SECTION_HEIGHT_DP)
            val settled = awaitItem()

            // Act
            text = TEXT_AFTER
            val changed = awaitItem()

            // Assert
            assertFalse(actual = settled.sent().pending)
            assertEquals(expected = TEXT_BEFORE, actual = settled.slotText())
            assertEquals(expected = TEXT_AFTER, actual = changed.slotText())
            assertTrue(actual = changed.sent().revision > settled.sent().revision)
        }
    }

    @Composable
    private fun SectionWithText(text: () -> String) {
        ConsumerComponent(
            catalogVersion = SESSION_CATALOG,
            name = SECTION,
            slots = mapOf(
                CONTENT_SLOT to {
                    Box(modifier = Modifier.size(width = CONTENT_WIDTH_DP.dp, height = CONTENT_HEIGHT_DP.dp)) {
                        ScaledBasicText(text = text(), style = robotoStyle(sizeSp = TEXT_SIZE_SP))
                    }
                },
            ),
        )
    }

    private fun LiveScreen.reportSection(frame: ScreenFrame, height: Float) {
        val space = SlotSpace(maxWidth = SECTION_WIDTH_DP, maxHeight = null)
        measured(
            revision = frame.sent().revision,
            components = listOf(
                frame.reportOf(
                    name = SECTION,
                    width = SECTION_WIDTH_DP,
                    height = height,
                    slots = mapOf(CONTENT_SLOT to space),
                ),
            ),
        )
    }

    private fun ScreenFrame.slotText(): String {
        val nodes = component(name = SECTION).slots.getValue(key = CONTENT_SLOT).nodes
        return assertIs<DocumentNode.Text>(value = nodes.single()).text
    }
}
