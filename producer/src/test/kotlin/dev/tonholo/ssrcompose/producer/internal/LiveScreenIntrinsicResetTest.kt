package dev.tonholo.ssrcompose.producer.internal

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import app.cash.turbine.test
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import dev.tonholo.ssrcompose.producer.internal.hole.HoleLayout
import dev.tonholo.ssrcompose.producer.internal.reader.NotSendableReason
import dev.tonholo.ssrcompose.producer.testing.SESSION_CATALOG
import dev.tonholo.ssrcompose.producer.testing.ShownText
import dev.tonholo.ssrcompose.producer.testing.robotoStyle
import dev.tonholo.ssrcompose.producer.testing.testLiveScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest

private const val COMPONENT_NAME = "Badge"
private const val PARAGRAPH_SENTENCES = 20
private const val SENTENCE = "A long paragraph of server text. "
private const val TEXT_SIZE_SP = 14
private const val OVERSIZED_DP = 5_000
private const val SIBLING_DP = 10
private const val ROW_SIBLING_HEIGHT_DP = 40
private const val QUERY_SIDE_PX = 100
private const val FIRST_TEXT = "Welcome"
private const val SECOND_TEXT = "Updated"
private val SETTLE_TIME = 1.seconds
private val IDLE_TIME = 1.seconds
private val INTRINSIC_REFUSAL = ScreenFrame.NotSendable(reason = NotSendableReason.ComponentIntrinsicSize)

@OptIn(ExperimentalCoroutinesApi::class)
class LiveScreenIntrinsicResetTest {
    @Test
    fun `given a refused Column with a long text, when its intrinsic width is dropped, then the screen is sent`() = runTest {
        // Arrange
        var asksIntrinsicSize by mutableStateOf(value = true)
        val screen = testLiveScreen {
            Column(modifier = if (asksIntrinsicSize) Modifier.width(intrinsicSize = IntrinsicSize.Max) else Modifier) {
                ScaledBasicText(
                    text = SENTENCE.repeat(n = PARAGRAPH_SENTENCES),
                    style = robotoStyle(sizeSp = TEXT_SIZE_SP),
                )
                Badge()
            }
        }

        screen.frames().test {
            val refused = awaitItem()

            // Act
            asksIntrinsicSize = false
            val next = awaitItem()

            // Assert
            assertEquals(expected = INTRINSIC_REFUSAL, actual = refused)
            assertIs<ScreenFrame.Sent>(value = next)
        }
    }

    @Test
    fun `given a refused full width layout, when its intrinsic width is dropped, then the screen is sent`() = runTest {
        // Arrange
        var asksIntrinsicSize by mutableStateOf(value = true)
        val screen = testLiveScreen {
            FullWidthAsker(asks = asksIntrinsicSize)
        }

        screen.frames().test {
            val refused = awaitItem()

            // Act
            asksIntrinsicSize = false
            val next = awaitItem()

            // Assert
            assertEquals(expected = INTRINSIC_REFUSAL, actual = refused)
            assertIs<ScreenFrame.Sent>(value = next)
        }
    }

    @Test
    fun `given a refused Column with a very wide sibling, when its intrinsic width is dropped, then it is sent`() = runTest {
        // Arrange
        var asksIntrinsicSize by mutableStateOf(value = true)
        val screen = testLiveScreen {
            Column(modifier = if (asksIntrinsicSize) Modifier.width(intrinsicSize = IntrinsicSize.Max) else Modifier) {
                Box(modifier = Modifier.size(width = OVERSIZED_DP.dp, height = SIBLING_DP.dp))
                Badge()
            }
        }

        screen.frames().test {
            val refused = awaitItem()

            // Act
            asksIntrinsicSize = false
            val next = awaitItem()

            // Assert
            assertEquals(expected = INTRINSIC_REFUSAL, actual = refused)
            assertIs<ScreenFrame.Sent>(value = next)
        }
    }

    @Test
    fun `given a refused Row with a very tall sibling, when its intrinsic height is dropped, then it is sent`() = runTest {
        // Arrange
        var asksIntrinsicSize by mutableStateOf(value = true)
        val screen = testLiveScreen {
            Row(modifier = if (asksIntrinsicSize) Modifier.height(intrinsicSize = IntrinsicSize.Min) else Modifier) {
                Box(modifier = Modifier.size(width = SIBLING_DP.dp, height = OVERSIZED_DP.dp))
                Badge()
            }
        }

        screen.frames().test {
            val refused = awaitItem()

            // Act
            asksIntrinsicSize = false
            val next = awaitItem()

            // Assert
            assertEquals(expected = INTRINSIC_REFUSAL, actual = refused)
            assertIs<ScreenFrame.Sent>(value = next)
        }
    }

    @Test
    fun `given a refused screen that keeps asking, when a text elsewhere changes, then it stays refused`() = runTest {
        // Arrange
        var text by mutableStateOf(value = FIRST_TEXT)
        var shownText = ""
        val screen = testLiveScreen {
            Column {
                FullWidthAsker(asks = true)
                ShownText(text = text)
                SideEffect { shownText = text }
            }
        }

        screen.frames().test {
            val refused = awaitItem()

            // Act
            text = SECOND_TEXT
            advanceTimeBy(delayTime = SETTLE_TIME)

            // Assert
            assertEquals(expected = INTRINSIC_REFUSAL, actual = refused)
            assertEquals(expected = SECOND_TEXT, actual = shownText)
            expectNoEvents()
        }
    }

    @Test
    fun `given a marked component behind an image, when both causes go one at a time, then the screen is sent`() =
        runTest {
            // Arrange
            var asksIntrinsicSize by mutableStateOf(value = true)
            var showsImage by mutableStateOf(value = true)
            val screen = testLiveScreen {
                Box {
                    if (showsImage) {
                        Image(
                            painter = ColorPainter(color = Color.Red),
                            contentDescription = null,
                            modifier = Modifier.size(size = SIBLING_DP.dp),
                        )
                    }
                    FullWidthAsker(asks = asksIntrinsicSize)
                }
            }

            screen.frames().test {
                val refused = awaitItem()
                asksIntrinsicSize = false
                advanceTimeBy(delayTime = SETTLE_TIME)

                // Act
                showsImage = false
                val next = awaitItem()

                // Assert
                assertEquals(expected = ScreenFrame.NotSendable(reason = NotSendableReason.Image), actual = refused)
                assertIs<ScreenFrame.Sent>(value = next)
            }
        }

    @Test
    fun `given a refused screen with no change, when time passes, then it is not measured again`() = runTest {
        // Arrange
        var measures = 0
        val screen = testLiveScreen { AskingParent(onMeasured = { measures++ }) }

        screen.frames().test {
            awaitItem()
            advanceTimeBy(delayTime = SETTLE_TIME)
            val measuresWhenSettled = measures

            // Act
            advanceTimeBy(delayTime = IDLE_TIME)

            // Assert
            assertEquals(expected = measuresWhenSettled, actual = measures)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `given a Row still asking inside a Column that stops, when the Row stops too, then it is sent`() = runTest {
        // Arrange
        var outerAsks by mutableStateOf(value = true)
        var innerAsks by mutableStateOf(value = true)
        var text by mutableStateOf(value = FIRST_TEXT)
        var shownText = ""
        val screen = testLiveScreen {
            Column {
                ColumnOverRow(outerAsks = outerAsks, innerAsks = innerAsks)
                ShownText(text = text)
                SideEffect { shownText = text }
            }
        }

        screen.frames().test {
            val refused = awaitItem()

            // Act
            outerAsks = false
            advanceTimeBy(delayTime = SETTLE_TIME)
            text = SECOND_TEXT
            advanceTimeBy(delayTime = SETTLE_TIME)

            // Assert
            assertEquals(expected = INTRINSIC_REFUSAL, actual = refused)
            assertEquals(expected = SECOND_TEXT, actual = shownText)
            expectNoEvents()

            // Act
            innerAsks = false
            val next = awaitItem()

            // Assert
            assertIs<ScreenFrame.Sent>(value = next)
        }
    }

    @Test
    fun `given a Box still asking inside a layout that stops, when the Box stops too, then it is sent`() = runTest {
        // Arrange
        var outerAsks by mutableStateOf(value = true)
        var innerAsks by mutableStateOf(value = true)
        var text by mutableStateOf(value = FIRST_TEXT)
        var shownText = ""
        val screen = testLiveScreen {
            Column {
                AskerOverBox(outerAsks = outerAsks, innerAsks = innerAsks)
                ShownText(text = text)
                SideEffect { shownText = text }
            }
        }

        screen.frames().test {
            val refused = awaitItem()

            // Act
            outerAsks = false
            advanceTimeBy(delayTime = SETTLE_TIME)
            text = SECOND_TEXT
            advanceTimeBy(delayTime = SETTLE_TIME)

            // Assert
            assertEquals(expected = INTRINSIC_REFUSAL, actual = refused)
            assertEquals(expected = SECOND_TEXT, actual = shownText)
            expectNoEvents()

            // Act
            innerAsks = false
            val next = awaitItem()

            // Assert
            assertIs<ScreenFrame.Sent>(value = next)
        }
    }

    @Test
    fun `given nested askers in a LookaheadScope, when both stop one at a time, then it is sent`() = runTest {
        // Arrange
        var outerAsks by mutableStateOf(value = true)
        var innerAsks by mutableStateOf(value = true)
        var text by mutableStateOf(value = FIRST_TEXT)
        var shownText = ""
        val screen = testLiveScreen {
            Column {
                LookaheadScope { ColumnOverRow(outerAsks = outerAsks, innerAsks = innerAsks) }
                ShownText(text = text)
                SideEffect { shownText = text }
            }
        }

        screen.frames().test {
            val refused = awaitItem()

            // Act
            outerAsks = false
            advanceTimeBy(delayTime = SETTLE_TIME)
            text = SECOND_TEXT
            advanceTimeBy(delayTime = SETTLE_TIME)

            // Assert
            assertEquals(expected = INTRINSIC_REFUSAL, actual = refused)
            assertEquals(expected = SECOND_TEXT, actual = shownText)
            expectNoEvents()

            // Act
            innerAsks = false
            val next = awaitItem()

            // Assert
            assertIs<ScreenFrame.Sent>(value = next)
        }
    }

    @Test
    fun `given a layout asking in placement, when a text elsewhere changes, then it stays refused`() = runTest {
        // Arrange
        var text by mutableStateOf(value = FIRST_TEXT)
        var shownText = ""
        val screen = testLiveScreen {
            Column {
                AskingInPlacement(asks = { true })
                ShownText(text = text)
                SideEffect { shownText = text }
            }
        }

        screen.frames().test {
            val refused = awaitItem()

            // Act
            text = SECOND_TEXT
            advanceTimeBy(delayTime = SETTLE_TIME)

            // Assert
            assertEquals(expected = INTRINSIC_REFUSAL, actual = refused)
            assertEquals(expected = SECOND_TEXT, actual = shownText)
            expectNoEvents()
        }
    }

    @Test
    fun `given a layout asking in placement, when a state read only there stops it, then it is sent`() = runTest {
        // Arrange
        var asksIntrinsicSize by mutableStateOf(value = true)
        val screen = testLiveScreen { AskingInPlacement(asks = { asksIntrinsicSize }) }

        screen.frames().test {
            val refused = awaitItem()

            // Act
            asksIntrinsicSize = false
            val next = awaitItem()

            // Assert
            assertEquals(expected = INTRINSIC_REFUSAL, actual = refused)
            assertIs<ScreenFrame.Sent>(value = next)
        }
    }

    @Test
    fun `given a Column asking over a LookaheadScope, when it stops after a text change, then it is sent`() = runTest {
        // Arrange
        var asks by mutableStateOf(value = true)
        var text by mutableStateOf(value = FIRST_TEXT)
        var shownText = ""
        val screen = testLiveScreen {
            Column {
                Column(modifier = if (asks) Modifier.width(intrinsicSize = IntrinsicSize.Max) else Modifier) {
                    LookaheadScope { Badge() }
                }
                ShownText(text = text)
                SideEffect { shownText = text }
            }
        }

        screen.frames().test {
            val refused = awaitItem()

            // Act
            text = SECOND_TEXT
            advanceTimeBy(delayTime = SETTLE_TIME)

            // Assert
            assertEquals(expected = INTRINSIC_REFUSAL, actual = refused)
            assertEquals(expected = SECOND_TEXT, actual = shownText)
            expectNoEvents()

            // Act
            asks = false
            val next = awaitItem()

            // Assert
            assertIs<ScreenFrame.Sent>(value = next)
        }
    }

    @Test
    fun `given a Row asking over a LookaheadScope, when it stops after a text change, then it is sent`() = runTest {
        // Arrange
        var asks by mutableStateOf(value = true)
        var text by mutableStateOf(value = FIRST_TEXT)
        var shownText = ""
        val screen = testLiveScreen {
            Column {
                Row(modifier = if (asks) Modifier.height(intrinsicSize = IntrinsicSize.Min) else Modifier) {
                    Box(modifier = Modifier.size(width = SIBLING_DP.dp, height = ROW_SIBLING_HEIGHT_DP.dp))
                    LookaheadScope { Badge() }
                }
                ShownText(text = text)
                SideEffect { shownText = text }
            }
        }

        screen.frames().test {
            val refused = awaitItem()

            // Act
            text = SECOND_TEXT
            advanceTimeBy(delayTime = SETTLE_TIME)

            // Assert
            assertEquals(expected = INTRINSIC_REFUSAL, actual = refused)
            assertEquals(expected = SECOND_TEXT, actual = shownText)
            expectNoEvents()

            // Act
            asks = false
            val next = awaitItem()

            // Assert
            assertIs<ScreenFrame.Sent>(value = next)
        }
    }

    @Test
    fun `given a placement query over a LookaheadScope, when it stops after a text change, then it is sent`() = runTest {
        // Arrange
        var asks by mutableStateOf(value = true)
        var text by mutableStateOf(value = FIRST_TEXT)
        var shownText = ""
        val screen = testLiveScreen {
            Column {
                AskingInPlacement(asks = { asks }) { LookaheadScope { Badge() } }
                ShownText(text = text)
                SideEffect { shownText = text }
            }
        }

        screen.frames().test {
            val refused = awaitItem()

            // Act
            text = SECOND_TEXT
            advanceTimeBy(delayTime = SETTLE_TIME)

            // Assert
            assertEquals(expected = INTRINSIC_REFUSAL, actual = refused)
            assertEquals(expected = SECOND_TEXT, actual = shownText)
            expectNoEvents()

            // Act
            asks = false
            val next = awaitItem()

            // Assert
            assertIs<ScreenFrame.Sent>(value = next)
        }
    }

    @Test
    fun `given a layout modifier asking over a Box, when it stops after a text change, then it is sent`() = runTest {
        // Arrange
        val state = AskingScreenState()
        val screen = testLiveScreen {
            state.Screen {
                Box(
                    modifier = Modifier.layout { measurable, constraints ->
                        if (state.asks) measurable.maxIntrinsicWidth(height = QUERY_SIDE_PX)
                        val placeable = measurable.measure(constraints = constraints)
                        layout(width = placeable.width, height = placeable.height) {
                            placeable.place(x = 0, y = 0)
                        }
                    },
                ) { Badge() }
            }
        }

        screen.frames().test {
            val refused = awaitItem()

            // Act
            state.text = SECOND_TEXT
            advanceTimeBy(delayTime = SETTLE_TIME)

            // Assert
            assertEquals(expected = INTRINSIC_REFUSAL, actual = refused)
            assertEquals(expected = SECOND_TEXT, actual = state.shownText)
            expectNoEvents()

            // Act
            state.asks = false
            val next = awaitItem()

            // Assert
            assertIs<ScreenFrame.Sent>(value = next)
            expectNoEvents()
        }
    }

    @Test
    fun `given an asker inside BoxWithConstraints, when it stops after a text change, then it is sent`() = runTest {
        // Arrange
        val state = AskingScreenState()
        val screen = testLiveScreen {
            state.Screen { BoxWithConstraints { FullWidthAsker(asks = state.asks) } }
        }

        screen.frames().test {
            val refused = awaitItem()

            // Act
            state.text = SECOND_TEXT
            advanceTimeBy(delayTime = SETTLE_TIME)

            // Assert
            assertEquals(expected = INTRINSIC_REFUSAL, actual = refused)
            assertEquals(expected = SECOND_TEXT, actual = state.shownText)
            expectNoEvents()

            // Act
            state.asks = false
            val next = awaitItem()

            // Assert
            assertIs<ScreenFrame.Sent>(value = next)
            expectNoEvents()
        }
    }

    @Test
    fun `given a layout asking one hole twice over two holes, when it stops after a text change, then it is sent`() =
        runTest {
            // Arrange
            val state = AskingScreenState()
            val screen = testLiveScreen {
                state.Screen { AskerOverTwoHoles(askedHoles = if (state.asks) listOf(0, 0, 1) else emptyList()) }
            }

            screen.frames().test {
                val refused = awaitItem()

                // Act
                state.text = SECOND_TEXT
                advanceTimeBy(delayTime = SETTLE_TIME)

                // Assert
                assertEquals(expected = INTRINSIC_REFUSAL, actual = refused)
                assertEquals(expected = SECOND_TEXT, actual = state.shownText)
                expectNoEvents()

                // Act
                state.asks = false
                val next = awaitItem()

                // Assert
                assertIs<ScreenFrame.Sent>(value = next)
                expectNoEvents()
            }
        }

    @Test
    fun `given a layout asking only the second of two holes, when it stops after a text change, then it is sent`() =
        runTest {
            // Arrange
            val state = AskingScreenState()
            val screen = testLiveScreen {
                state.Screen { AskerOverTwoHoles(askedHoles = if (state.asks) listOf(1) else emptyList()) }
            }

            screen.frames().test {
                val refused = awaitItem()

                // Act
                state.text = SECOND_TEXT
                advanceTimeBy(delayTime = SETTLE_TIME)

                // Assert
                assertEquals(expected = INTRINSIC_REFUSAL, actual = refused)
                assertEquals(expected = SECOND_TEXT, actual = state.shownText)
                expectNoEvents()

                // Act
                state.asks = false
                val next = awaitItem()

                // Assert
                assertIs<ScreenFrame.Sent>(value = next)
                expectNoEvents()
            }
        }

    @Test
    fun `given an asker that is measured and not placed, when it stops asking, then it is refused until then and sent`() =
        runTest {
            // Arrange
            var asks by mutableStateOf(value = true)
            var text by mutableStateOf(value = FIRST_TEXT)
            var shownText = ""
            val screen = testLiveScreen {
                Column {
                    MeasuringWithoutPlacing { FullWidthAsker(asks = asks) }
                    ShownText(text = text)
                    SideEffect { shownText = text }
                }
            }

            screen.frames().test {
                val refused = awaitItem()

                // Act
                text = SECOND_TEXT
                advanceTimeBy(delayTime = SETTLE_TIME)

                // Assert
                assertEquals(expected = INTRINSIC_REFUSAL, actual = refused)
                assertEquals(expected = SECOND_TEXT, actual = shownText)
                expectNoEvents()

                // Act
                asks = false
                val next = awaitItem()

                // Assert
                assertIs<ScreenFrame.Sent>(value = next)
            }
        }

    @Test
    fun `given a placed layout that asks a hole it measures and never places, when text changes, then it stays refused`() =
        runTest {
            // Arrange
            val state = AskingScreenState()
            val screen = testLiveScreen {
                state.Screen { AskingHoleWithoutPlacingIt(asks = { state.asks }) }
            }

            screen.frames().test {
                val refused = awaitItem()

                // Act
                state.text = SECOND_TEXT
                advanceTimeBy(delayTime = SETTLE_TIME)

                // Assert
                assertEquals(expected = INTRINSIC_REFUSAL, actual = refused)
                assertEquals(expected = SECOND_TEXT, actual = state.shownText)
                expectNoEvents()
            }
        }

    @Test
    fun `given a hole moved from an asking layout to a plain one, when the state changes, then it is sent`() = runTest {
        // Arrange
        var moved by mutableStateOf(value = false)
        val screen = testLiveScreen {
            val movable = remember { movableContentOf { Badge() } }
            if (moved) Box { movable() } else FullWidthAsker(asks = true, content = movable)
        }

        screen.frames().test {
            val refused = awaitItem()

            // Act
            moved = true
            val next = awaitItem()

            // Assert
            assertEquals(expected = INTRINSIC_REFUSAL, actual = refused)
            assertIs<ScreenFrame.Sent>(value = next)
        }
    }

    private class AskingScreenState {
        var asks by mutableStateOf(value = true)
        var text by mutableStateOf(value = FIRST_TEXT)
        var shownText = ""

        @Composable
        fun Screen(shape: @Composable () -> Unit) {
            Column {
                shape()
                ShownText(text = text)
                SideEffect { shownText = text }
            }
        }
    }

    @Composable
    private fun AskerOverTwoHoles(askedHoles: List<Int>) {
        Layout(content = {
            Badge()
            Badge()
        }) { measurables, constraints ->
            askedHoles.forEach { index ->
                measurables[index].maxIntrinsicWidth(height = QUERY_SIDE_PX)
            }
            val placeables = measurables.map { it.measure(constraints = constraints) }
            layout(width = placeables.maxOf { it.width }, height = placeables.sumOf { it.height }) {
                placeables.forEach { it.place(x = 0, y = 0) }
            }
        }
    }

    @Composable
    private fun MeasuringWithoutPlacing(content: @Composable () -> Unit) {
        Layout(content = content) { measurables, constraints ->
            measurables.forEach { it.measure(constraints = constraints) }
            layout(width = 0, height = 0) {}
        }
    }

    @Composable
    private fun AskingHoleWithoutPlacingIt(asks: () -> Boolean) {
        Layout(content = { Badge() }) { measurables, constraints ->
            val measurable = measurables.single()
            if (asks()) measurable.maxIntrinsicWidth(height = QUERY_SIDE_PX)
            measurable.measure(constraints = constraints)
            layout(width = 0, height = 0) {}
        }
    }

    @Composable
    private fun Badge() {
        HoleLayout(catalogVersion = SESSION_CATALOG, name = COMPONENT_NAME)
    }

    @Composable
    private fun FullWidthAsker(asks: Boolean, content: @Composable () -> Unit = { Badge() }) {
        Layout(content = content, modifier = Modifier.fillMaxWidth()) { measurables, constraints ->
            val measurable = measurables.single()
            if (asks) measurable.maxIntrinsicWidth(height = QUERY_SIDE_PX)
            val placeable = measurable.measure(constraints = constraints.copy(minWidth = 0))
            layout(width = constraints.maxWidth, height = placeable.height) {
                placeable.place(x = 0, y = 0)
            }
        }
    }

    @Composable
    private fun AskingParent(onMeasured: () -> Unit) {
        Layout(content = { Badge() }) { measurables, constraints ->
            onMeasured()
            val measurable = measurables.single()
            measurable.maxIntrinsicWidth(height = QUERY_SIDE_PX)
            val placeable = measurable.measure(constraints = constraints)
            layout(width = placeable.width, height = placeable.height) {
                placeable.place(x = 0, y = 0)
            }
        }
    }

    @Composable
    private fun ColumnOverRow(outerAsks: Boolean, innerAsks: Boolean) {
        Column(modifier = if (outerAsks) Modifier.width(intrinsicSize = IntrinsicSize.Max) else Modifier) {
            Box(modifier = Modifier.size(width = OVERSIZED_DP.dp, height = SIBLING_DP.dp))
            Row(modifier = if (innerAsks) Modifier.height(intrinsicSize = IntrinsicSize.Min) else Modifier) {
                Badge()
            }
        }
    }

    @Composable
    private fun AskerOverBox(outerAsks: Boolean, innerAsks: Boolean) {
        FullWidthAsker(asks = outerAsks) {
            Box(modifier = if (innerAsks) Modifier.width(intrinsicSize = IntrinsicSize.Max) else Modifier) {
                Badge()
            }
        }
    }

    @Composable
    private fun AskingInPlacement(asks: () -> Boolean, content: @Composable () -> Unit = { Badge() }) {
        Layout(content = content) { measurables, constraints ->
            val measurable = measurables.single()
            val placeable = measurable.measure(constraints = constraints)
            layout(width = placeable.width, height = placeable.height) {
                if (asks()) measurable.maxIntrinsicWidth(height = QUERY_SIDE_PX)
                placeable.place(x = 0, y = 0)
            }
        }
    }
}
