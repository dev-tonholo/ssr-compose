package dev.tonholo.ssrcompose.producer.testing

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.producer.internal.scene.ScreenScene
import kotlin.concurrent.thread

private const val UNWRITTEN_TEXT = "Unwritten"
private const val BOX_SIZE_DP = 10
private const val LIST_HEIGHT_DP = 100
private const val ROW_COUNT = 20
private const val LAZY_ROW_COUNT = 1_000
private const val FRAME_LIMIT = 20

/**
 * A screen with a scrolling column, a lazy list, and a size callback and a measure block that write states. During its
 * first layout, another thread writes [foreign]. Another thread also announces what the size callback and the lists
 * write, so that the layout step sees those states too.
 */
internal class LayoutWritingScreen(
    private val sizedText: String,
    private val measuredText: String,
    private val foreignText: String,
) {
    val foreign = mutableStateOf(UNWRITTEN_TEXT)
    private val sized = mutableStateOf(UNWRITTEN_TEXT)
    private val measured = mutableStateOf(UNWRITTEN_TEXT)
    private var foreignWritten = false

    @Composable
    fun Content() {
        Column {
            Box(
                modifier = Modifier.size(BOX_SIZE_DP.dp).onSizeChanged {
                    sized.value = sizedText
                    announceWritesFromAnotherThread()
                },
            )
            BoxWithConstraints { ShownText(text = sized.value) }
            Layout { _, _ ->
                measured.value = measuredText
                writeForeignOnce()
                layout(width = 0, height = 0) {}
            }
            ShownText(text = measured.value)
            ShownText(text = foreign.value)
            Lists()
            Layout { _, _ ->
                announceWritesFromAnotherThread()
                layout(width = 0, height = 0) {}
            }
        }
    }

    @Composable
    private fun Lists() {
        Column(modifier = Modifier.height(LIST_HEIGHT_DP.dp).verticalScroll(rememberScrollState())) {
            repeat(ROW_COUNT) { row -> ShownText(text = "row $row") }
        }
        LazyColumn(modifier = Modifier.height(LIST_HEIGHT_DP.dp)) {
            items(count = LAZY_ROW_COUNT) { row -> ShownText(text = "item $row") }
        }
    }

    private fun announceWritesFromAnotherThread() {
        thread { Snapshot.sendApplyNotifications() }.join()
    }

    private fun writeForeignOnce() {
        if (foreignWritten) return
        foreignWritten = true
        thread { Snapshot.withMutableSnapshot { foreign.value = foreignText } }.join()
    }
}

/** Renders until the scene asks for no more frames, and gives up on a scene that never stops asking. */
internal fun ScreenScene.renderUntilIdle() {
    var frames = 0
    do {
        render()
        frames++
    } while (hasInvalidations() && frames < FRAME_LIMIT)
}

/** The texts of the screen itself, without the rows of its lists. */
internal fun ScreenScene.writtenTexts(): List<String> = rootChildrenSummary().mapNotNull { it.text }
