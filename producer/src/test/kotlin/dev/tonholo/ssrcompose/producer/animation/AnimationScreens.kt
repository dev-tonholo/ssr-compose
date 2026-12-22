package dev.tonholo.ssrcompose.producer.animation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.producer.testing.ShownText

internal const val QUIET_SCREEN = "quiet"
internal const val NEW_SCREEN = "new"
internal const val WRITE_PREFIX = "Write "
private const val ROW_PADDING_DP = 4
private const val GAP_DP = 8

/** The screens of one measurement, each [rows] rows of two texts under one title. */
internal class AnimationScreens(
    private val rows: Int,
    private val written: State<Int>,
    private val frames: FrameLog,
) {
    fun byName(): Map<String, @Composable () -> Unit> = mapOf(
        QUIET_SCREEN to { Rows(title = "$WRITE_PREFIX${written.value}") },
        NEW_SCREEN to { Rows(title = "New") },
        AnimationKind.Text.label to { ChangingText() },
        AnimationKind.Unchanged.label to { Unchanged() },
    )

    @Composable
    private fun ChangingText() {
        var tick by remember { mutableIntStateOf(value = 0) }
        EveryFrame { tick++ }
        Rows(title = "Tick $tick")
    }

    @Composable
    private fun Unchanged() {
        EveryFrame {}
        Rows(title = "Still")
    }

    @Composable
    private fun EveryFrame(onFrame: () -> Unit) {
        LaunchedEffect(Unit) {
            val log = frames.join()
            while (true) {
                withFrameNanos {}
                log.rendered()
                onFrame()
            }
        }
    }

    @Composable
    private fun Rows(title: String) {
        Column(modifier = Modifier.fillMaxWidth().verticalScroll(state = rememberScrollState())) {
            ShownText(text = title)
            repeat(rows) { row ->
                Row(modifier = Modifier.fillMaxWidth().padding(ROW_PADDING_DP.dp)) {
                    ShownText(text = "Row $row")
                    Spacer(modifier = Modifier.width(GAP_DP.dp))
                    ShownText(text = "Value $row")
                }
            }
        }
    }
}
