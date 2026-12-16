package dev.tonholo.ssrcompose.consumer.testing

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import kotlin.coroutines.CoroutineContext
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers

/** Runs a test in a desktop scene as large as the root in dp at [density], and releases the scene afterward. */
internal inline fun <T> withDesktopScene(
    context: CoroutineContext = Dispatchers.Unconfined,
    density: Float = 1f,
    block: (ImageComposeScene) -> T,
): T = ImageComposeScene(
    width = (ROOT_SIDE_DP * density).roundToInt(),
    height = (ROOT_SIDE_DP * density).roundToInt(),
    density = Density(density = density),
    coroutineContext = context,
).use(block = block)
