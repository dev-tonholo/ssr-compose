package dev.tonholo.ssrcompose.contracttests

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.producer.LocalConsumer
import dev.tonholo.ssrcompose.producer.ScaledBasicText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.yield

private const val ROWS = 20
private const val ROW_HEIGHT_DP = 100
private const val TAP_X = 50f
private const val TAP_Y = 150f
private const val ROW_UNDER_THE_TAP = 1
private const val SCROLLED_ROWS = 10
private const val SCROLL_BY = SCROLLED_ROWS * ROW_HEIGHT_DP.toFloat()
private const val SCROLL_FRAMES = 60
private val FRAME_TIME = 16.milliseconds

class ScrolledClickContractTest {
    @Test
    fun `given clickable rows in a scroll, when one is tapped before and after scrolling, then each tap counts once`() {
        // Arrange
        val producer = producer { ClickableRows() }
        var afterFirstTap = emptySet<String>()
        var afterSecondTap = emptySet<String>()

        // Act
        runProducerScreen(
            producer = producer,
            bindings = ComponentBindings {},
            serverSide = { connection -> RecordingConnection(delegate = connection) },
        ) { screen ->
            val scene = screen.scene
            screen.drawUntil { rowText(row = 0, taps = 0) in scene.texts() }
            scene.tap()
            screen.drawUntil { scene.tappedRows().size == 1 }
            afterFirstTap = scene.tappedRows()
            scene.scrollDown()
            scene.tap()
            screen.drawUntil { scene.tappedRows().size == 2 }
            afterSecondTap = scene.tappedRows()
        }

        // Assert
        val first = rowText(row = ROW_UNDER_THE_TAP, taps = 1)
        val second = rowText(row = SCROLLED_ROWS + ROW_UNDER_THE_TAP, taps = 1)
        assertEquals(expected = setOf(first), actual = afterFirstTap)
        assertEquals(expected = setOf(first, second), actual = afterSecondTap)
    }
}

private fun rowText(row: Int, taps: Int) = "Row $row tapped $taps times"

@Composable
private fun ClickableRows() {
    Column(modifier = Modifier.fillMaxWidth().verticalScroll(state = rememberScrollState())) {
        repeat(times = ROWS) { row ->
            key(row) { ClickableRow(row = row) }
        }
    }
}

@Composable
private fun ClickableRow(row: Int) {
    var taps by remember { mutableIntStateOf(value = 0) }
    Box(modifier = Modifier.fillMaxWidth().height(height = ROW_HEIGHT_DP.dp).clickable { taps++ }) {
        ScaledBasicText(
            text = rowText(row = row, taps = taps),
            style = TextStyle(fontFamily = LocalConsumer.current.fonts.default),
        )
    }
}

private fun ImageComposeScene.tap() {
    val position = Offset(x = TAP_X, y = TAP_Y)
    sendPointerEvent(eventType = PointerEventType.Press, position = position)
    sendPointerEvent(eventType = PointerEventType.Release, position = position)
}

private suspend fun ImageComposeScene.scrollDown() {
    val scroll = nodes().first { node -> SemanticsActions.ScrollBy in node.config }
    val scrollBy = assertNotNull(actual = scroll.config[SemanticsActions.ScrollBy].action)
    assertTrue(actual = scrollBy(0f, SCROLL_BY))
    repeat(times = SCROLL_FRAMES) { frame ->
        yield()
        render(nanoTime = (FRAME_TIME * frame).inWholeNanoseconds).close()
    }
    val position = nodes().firstNotNullOf { node ->
        node.config.getOrNull(key = SemanticsProperties.VerticalScrollAxisRange)
    }
    assertEquals(expected = SCROLL_BY, actual = position.value())
}

private fun ImageComposeScene.tappedRows(): Set<String> {
    val untouched = List(size = ROWS) { row -> rowText(row = row, taps = 0) }
    return texts() - untouched.toSet()
}

private fun ImageComposeScene.texts(): Set<String> =
    nodes().flatMap { node -> node.config.getOrNull(key = SemanticsProperties.Text).orEmpty() }.map { it.text }.toSet()

private fun ImageComposeScene.nodes(): Sequence<SemanticsNode> =
    semanticsOwners.asSequence().flatMap { owner -> owner.unmergedRootSemanticsNode.withDescendants() }

private fun SemanticsNode.withDescendants(): Sequence<SemanticsNode> =
    sequenceOf(this) + children.asSequence().flatMap { child -> child.withDescendants() }
