package dev.tonholo.ssrcompose.consumer.testing

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers

/** Runs a test in a desktop scene at unit density and releases the scene afterward. */
internal inline fun <T> withDesktopScene(
    context: CoroutineContext = Dispatchers.Unconfined,
    block: (ImageComposeScene) -> T,
): T = ImageComposeScene(
    width = ROOT_SIDE_DP.toInt(),
    height = ROOT_SIDE_DP.toInt(),
    density = Density(density = 1f),
    coroutineContext = context,
).use(block = block)
