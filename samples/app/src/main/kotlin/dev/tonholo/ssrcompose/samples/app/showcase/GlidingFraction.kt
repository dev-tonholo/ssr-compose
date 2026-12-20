package dev.tonholo.ssrcompose.samples.app.showcase

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember

private const val GLIDE_MILLIS = 1500

/**
 * A value that glides to [target] between server updates and jumps back at once when [target] goes down.
 * Read the returned [Animatable] in the draw phase.
 */
@Composable
internal fun rememberGlidingFraction(target: Float): Animatable<Float, *> {
    val fraction = remember { Animatable(initialValue = target) }
    LaunchedEffect(target) {
        if (target < fraction.value) {
            fraction.snapTo(targetValue = target)
        } else {
            fraction.animateTo(
                targetValue = target,
                animationSpec = tween(durationMillis = GLIDE_MILLIS, easing = LinearEasing),
            )
        }
    }
    return fraction
}
