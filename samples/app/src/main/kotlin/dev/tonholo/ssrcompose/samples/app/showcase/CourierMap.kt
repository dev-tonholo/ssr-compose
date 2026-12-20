package dev.tonholo.ssrcompose.samples.app.showcase

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private const val BACK_LABEL = "Back"
private const val LIVE_LABEL = "Live"
private const val PULSE_LABEL = "pulse"
private const val BLINK_LABEL = "blink"
private const val FULL_PROGRESS = 100f
private const val PREVIEW_PROGRESS = 40
private const val PULSE_MILLIS = 1400
private const val BLINK_MILLIS = 900
private const val BLINK_LOW = 0.35f
private const val PULSE_ALPHA = 0.28f
private const val SHADOW_ALPHA = 0.18f
private const val PIN_HEAD_LIFT = 3.1f
private const val PIN_SIDE = 0.8f
private const val PIN_SHOULDER = 0.55f

private val MapHeight = 300.dp
private val MapCorner = 28.dp
private val SideMargin = 20.dp
private val TopMargin = 12.dp
private val ButtonSize = 44.dp
private val TouchTarget = 48.dp
private val TouchExtra = (TouchTarget - ButtonSize) / 2
private val ButtonIconSize = 22.dp
private val ButtonShape = RoundedCornerShape(size = 22.dp)
private val LivePillShape = RoundedCornerShape(size = 20.dp)
private val LivePillHorizontal = 14.dp
private val LivePillVertical = 9.dp
private val LiveDotSize = 8.dp
private val LiveDotShape = RoundedCornerShape(size = 4.dp)
private val LiveGap = 8.dp
private val LiveTextSize = 13.sp
private val MarkerRadius = 19.dp
private val MarkerRingWidth = 4.dp
private val MarkerShadowOffset = 3.dp
private val MarkerIconSize = 24.dp
private val PinRadius = 14.dp
private val PinDotRadius = 5.dp
private val PinShadowRadius = 9.dp
private val PulseGrowth = 16.dp

/** A city map under a status bar with the courier gliding along the route, [progress] from 0 to 100. */
@Composable
internal fun CourierMap(progress: Int, modifier: Modifier = Modifier) {
    val fraction = rememberGlidingFraction(target = progress / FULL_PROGRESS)
    val pulse = rememberInfiniteTransition(label = PULSE_LABEL).animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(animation = tween(durationMillis = PULSE_MILLIS, easing = LinearEasing)),
        label = PULSE_LABEL,
    )
    val scooter = rememberVectorPainter(image = ShowcaseIcons.Scooter)
    val description = "Courier map, the courier is $progress percent of the way to you"
    Box(
        modifier = modifier
            .semantics { contentDescription = description }
            .fillMaxWidth()
            .height(height = MapHeight)
            .clip(shape = RoundedCornerShape(bottomStart = MapCorner, bottomEnd = MapCorner)),
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawWithCache {
                    val scene = CityScene(size = size, density = this)
                    val mapSize = IntSize(width = size.width.roundToInt(), height = size.height.roundToInt())
                    val city = obtainGraphicsLayer().apply {
                        record(density = this@drawWithCache, layoutDirection = layoutDirection, size = mapSize) {
                            with(scene) { drawBase() }
                        }
                    }
                    onDrawBehind {
                        drawLayer(graphicsLayer = city)
                        with(scene) {
                            drawTravelled(fraction = fraction.value)
                            drawPin(at = destination)
                            drawCourier(at = positionAt(fraction = fraction.value), pulse = pulse.value, icon = scooter)
                        }
                    }
                },
        )
        MapOverlay()
    }
}

@Composable
private fun MapOverlay(modifier: Modifier = Modifier) {
    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = SideMargin - TouchExtra, end = SideMargin)
            .padding(vertical = TopMargin - TouchExtra),
        horizontalArrangement = if (backDispatcher == null) Arrangement.End else Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (backDispatcher != null) BackButton(onClick = { backDispatcher.onBackPressed() })
        LivePill()
    }
}

@Composable
private fun BackButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size = TouchTarget)
            .clickable(onClickLabel = BACK_LABEL, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = BACK_LABEL },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier.size(size = ButtonSize).background(color = ShowcaseCard, shape = ButtonShape),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = rememberVectorPainter(image = ShowcaseIcons.ArrowBack),
                contentDescription = null,
                modifier = Modifier.size(size = ButtonIconSize),
                colorFilter = ColorFilter.tint(color = ShowcaseInk),
            )
        }
    }
}

@Composable
private fun LivePill(modifier: Modifier = Modifier) {
    val blink = rememberInfiniteTransition(label = BLINK_LABEL).animateFloat(
        initialValue = 1f,
        targetValue = BLINK_LOW,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = BLINK_MILLIS),
            repeatMode = RepeatMode.Reverse,
        ),
        label = BLINK_LABEL,
    )
    Row(
        modifier = modifier
            .background(color = ShowcaseCard, shape = LivePillShape)
            .padding(horizontal = LivePillHorizontal, vertical = LivePillVertical),
        horizontalArrangement = Arrangement.spacedBy(space = LiveGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(size = LiveDotSize)
                .graphicsLayer { alpha = blink.value }
                .background(color = ShowcaseAccent, shape = LiveDotShape),
        )
        BasicText(
            text = LIVE_LABEL,
            style = TextStyle(color = ShowcaseInk, fontSize = LiveTextSize, fontWeight = FontWeight.Bold),
        )
    }
}

private fun DrawScope.drawPin(at: Offset) {
    val radius = PinRadius.toPx()
    drawCircle(color = Color.Black.copy(alpha = SHADOW_ALPHA), radius = PinShadowRadius.toPx(), center = at)
    val head = Offset(x = at.x, y = at.y - radius * PIN_HEAD_LIFT)
    val pin = Path().apply {
        moveTo(x = at.x, y = at.y)
        lineTo(x = head.x - radius * PIN_SIDE, y = head.y + radius * PIN_SHOULDER)
        lineTo(x = head.x + radius * PIN_SIDE, y = head.y + radius * PIN_SHOULDER)
        close()
    }
    drawPath(path = pin, color = ShowcaseHighlight)
    drawCircle(color = ShowcaseHighlight, radius = radius, center = head)
    drawCircle(color = ShowcaseCard, radius = PinDotRadius.toPx(), center = head)
}

private fun DrawScope.drawCourier(at: Offset, pulse: Float, icon: Painter) {
    val radius = MarkerRadius.toPx()
    val pulseRadius = radius + PulseGrowth.toPx() * pulse
    drawCircle(color = ShowcaseAccent.copy(alpha = PULSE_ALPHA * (1 - pulse)), radius = pulseRadius, center = at)
    drawCircle(
        color = Color.Black.copy(alpha = SHADOW_ALPHA),
        radius = radius + MarkerRingWidth.toPx(),
        center = at + Offset(x = 0f, y = MarkerShadowOffset.toPx()),
    )
    drawCircle(color = ShowcaseCard, radius = radius + MarkerRingWidth.toPx(), center = at)
    drawCircle(color = ShowcaseAccent, radius = radius, center = at)
    val iconSize = MarkerIconSize.toPx()
    translate(left = at.x - iconSize / 2, top = at.y - iconSize / 2) {
        with(icon) {
            draw(size = Size(width = iconSize, height = iconSize), colorFilter = ColorFilter.tint(color = Color.White))
        }
    }
}

@PreviewLightDark
@Composable
private fun CourierMapPreview() {
    CourierMap(progress = PREVIEW_PROGRESS)
}
