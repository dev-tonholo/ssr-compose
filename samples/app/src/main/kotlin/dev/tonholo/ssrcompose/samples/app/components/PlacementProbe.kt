package dev.tonholo.ssrcompose.samples.app.components

import android.util.Log
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot

/** The log tag of [PlacementProbe]. */
internal const val PLACEMENT_LOG_TAG = "RowsPanelPlacement"

/** Text that logs each time it is placed or positioned, so a log shows when a scroll stops placing it and resumes. */
@Composable
internal fun PlacementProbe(label: String, modifier: Modifier = Modifier) {
    BasicText(
        text = label,
        modifier = modifier
            .onPlaced { Log.d(PLACEMENT_LOG_TAG, "$label onPlaced") }
            .onGloballyPositioned { coordinates ->
                Log.d(PLACEMENT_LOG_TAG, "$label onGloballyPositioned y=${coordinates.positionInRoot().y}")
            },
    )
}
