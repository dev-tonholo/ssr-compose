package dev.tonholo.ssrcompose.consumer.internal.document

import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.test.filters.SdkSuppress
import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.consumer.testing.DrawnTestDocument
import dev.tonholo.ssrcompose.consumer.testing.documentOf
import dev.tonholo.ssrcompose.consumer.testing.rootColorAt
import dev.tonholo.ssrcompose.consumer.testing.rootPixels
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.document.Decoration
import dev.tonholo.ssrcompose.core.document.DocumentColor
import dev.tonholo.ssrcompose.core.document.DocumentNode
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test

private const val BACKGROUND_ID = 2
private const val SCROLL_ID = 3
private const val FIRST_ROW_ID = 10
private const val VIEWPORT_SIDE = 300f
private const val ROWS = 60
private const val WHITE_ARGB = 0xFFFFFFFFu

private const val SHADOW_ROW = "shadow-row"
private const val LABEL = "label"
private const val ROW_PITCH = 100f
private const val ROW_X = 30f
private const val ROW_INSET_Y = 20f
private const val ROW_WIDTH = 200f
private const val ROW_HEIGHT = 40f
private const val ELEVATION = 12f
private const val BAR_WIDTH = 60f
private const val BAR_GAP = 14f
private const val BAR_HEIGHT = 8f
private const val SHADOW_PROBE_X = ROW_X + ROW_WIDTH - 30f
private const val SHADOW_PROBE_Y = ROW_INSET_Y + ROW_HEIGHT + 2f
private const val BAR_PROBE_X = ROW_X + BAR_WIDTH / 2f
private const val BAR_PROBE_Y = ROW_INSET_Y + ROW_HEIGHT + BAR_GAP + BAR_HEIGHT / 2f
private const val AWAY_DP = 1_500f
private const val AWAY_ROW = 15
private const val HIGH_CHANNEL = 0.9f
private const val LOW_CHANNEL = 0.1f

private const val PLAIN_ROW_HEIGHT = 50f
private const val VISIBLE_ROWS = 6
private const val FIRST_ROW_ARGB = 0xFF004080u
private const val RED_STEP = 4u
private const val RED_SHIFT = 16
private const val MIDDLE_DP = 1_500f

@SdkSuppress(minSdkVersion = Build.VERSION_CODES.O)
class RowLayersDeviceTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun given_a_row_with_a_shadow_and_a_bar_below_its_box__when_scrolled_away_and_back__then_the_pixels_are_the_same() {
        // Arrange
        val rows = List(size = ROWS) { index -> shadowRow(index = index) }
        val document = documentOf(scrollOnWhite(rows = rows, pitch = ROW_PITCH))
        composeRule.setContent { DrawnTestDocument(document = document, bindings = shadowRowBindings) }
        val before = composeRule.rootPixels()

        // Act
        composeRule.scrollByDp(delta = AWAY_DP)
        composeRule.onNodeWithText(text = rowLabel(index = AWAY_ROW)).assertIsDisplayed()
        composeRule.scrollByDp(delta = -AWAY_DP)
        val after = composeRule.rootPixels()

        // Assert
        val bar = composeRule.rootColorAt(pixels = before, xDp = BAR_PROBE_X, yDp = BAR_PROBE_Y)
        val shadow = composeRule.rootColorAt(pixels = before, xDp = SHADOW_PROBE_X, yDp = SHADOW_PROBE_Y)
        assertTrue(actual = bar.isMostlyRed(), message = "the bar below the box is not drawn: $bar")
        assertNotEquals(illegal = Color.White, actual = shadow, message = "the shadow is not drawn")
        assertEquals(expected = 0, actual = differingPixels(before = before, after = after))
    }

    @Test
    fun given_a_scrolled_list__when_the_activity_stops_and_starts__then_the_pixels_are_the_same() {
        // Arrange
        val rows = List(size = ROWS) { index -> plainRow(index = index) }
        val document = documentOf(scrollOnWhite(rows = rows, pitch = PLAIN_ROW_HEIGHT))
        composeRule.setContent { DrawnTestDocument(document = document) }
        composeRule.scrollByDp(delta = MIDDLE_DP)
        val before = composeRule.rootPixels()

        // Act
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        val after = composeRule.rootPixels()
        composeRule.scrollByDp(delta = VIEWPORT_SIDE)
        val further = composeRule.rootPixels()

        // Assert
        val firstBefore = (MIDDLE_DP / PLAIN_ROW_HEIGHT).toInt()
        val firstFurther = firstBefore + VISIBLE_ROWS
        assertEquals(expected = rowColors(first = firstBefore), actual = composeRule.shownRowColors(pixels = before))
        assertEquals(expected = 0, actual = differingPixels(before = before, after = after))
        assertEquals(expected = rowColors(first = firstFurther), actual = composeRule.shownRowColors(pixels = further))
    }
}

private val shadowRowBindings = ComponentBindings {
    bind(name = SHADOW_ROW) { placed ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(
                        color = Color.Red,
                        topLeft = Offset(x = 0f, y = size.height + BAR_GAP.dp.toPx()),
                        size = Size(width = BAR_WIDTH.dp.toPx(), height = BAR_HEIGHT.dp.toPx()),
                    )
                }
                .shadow(elevation = ELEVATION.dp)
                .background(color = Color.White),
        ) {
            BasicText(text = placed.text(name = LABEL))
        }
    }
}

private fun Color.isMostlyRed(): Boolean = red > HIGH_CHANNEL && green < LOW_CHANNEL && blue < LOW_CHANNEL

private fun rowLabel(index: Int) = "row $index"

private fun shadowRow(index: Int) = DocumentNode.Component(
    id = FIRST_ROW_ID + index,
    x = ROW_X,
    y = index * ROW_PITCH + ROW_INSET_Y,
    width = ROW_WIDTH,
    height = ROW_HEIGHT,
    maxWidth = ROW_WIDTH,
    maxHeight = ROW_HEIGHT,
    name = SHADOW_ROW,
    values = mapOf(LABEL to DataValue.Text(value = rowLabel(index = index))),
)

private fun rowArgb(index: Int): UInt = FIRST_ROW_ARGB + (index.toUInt() * RED_STEP shl RED_SHIFT)

private fun plainRow(index: Int) = DocumentNode.Box(
    id = FIRST_ROW_ID + index,
    x = 0f,
    y = index * PLAIN_ROW_HEIGHT,
    width = VIEWPORT_SIDE,
    height = PLAIN_ROW_HEIGHT,
    decoration = Decoration(background = DocumentColor(argb = rowArgb(index = index))),
)

private fun scrollOnWhite(rows: List<DocumentNode>, pitch: Float) = DocumentNode.Box(
    id = BACKGROUND_ID,
    x = 0f,
    y = 0f,
    width = VIEWPORT_SIDE,
    height = VIEWPORT_SIDE,
    decoration = Decoration(background = DocumentColor(argb = WHITE_ARGB)),
    children = listOf(
        DocumentNode.Scroll(
            id = SCROLL_ID,
            x = 0f,
            y = 0f,
            width = VIEWPORT_SIDE,
            height = VIEWPORT_SIDE,
            orientation = DocumentNode.Scroll.Orientation.Vertical,
            contentWidth = VIEWPORT_SIDE,
            contentHeight = rows.size * pitch,
            children = rows,
        ),
    ),
)

private fun ComposeContentTestRule.scrollByDp(delta: Float) {
    val deltaPx = with(density) { delta.dp.toPx() }
    onNode(matcher = hasScrollAction()).performSemanticsAction(key = SemanticsActions.ScrollBy) { scrollBy ->
        scrollBy(0f, deltaPx)
    }
    waitForIdle()
}

private fun rowColors(first: Int): List<Color> =
    List(size = VISIBLE_ROWS) { row -> Color(color = rowArgb(index = first + row).toInt()) }

private fun ComposeContentTestRule.shownRowColors(pixels: PixelMap): List<Color> =
    List(size = VISIBLE_ROWS) { row ->
        rootColorAt(pixels = pixels, xDp = VIEWPORT_SIDE / 2f, yDp = (row + 0.5f) * PLAIN_ROW_HEIGHT)
    }

private fun differingPixels(before: PixelMap, after: PixelMap): Int {
    assertEquals(expected = before.width to before.height, actual = after.width to after.height)
    return before.buffer.indices.count { pixel -> before.buffer[pixel] != after.buffer[pixel] }
}
