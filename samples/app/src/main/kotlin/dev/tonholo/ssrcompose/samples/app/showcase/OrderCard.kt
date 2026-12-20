package dev.tonholo.ssrcompose.samples.app.showcase

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.collections.immutable.persistentListOf

private val CardShape = RoundedCornerShape(size = 24.dp)
private val BadgeShape = RoundedCornerShape(size = 22.dp)
private val HairlineWidth = 1.dp
private val HeaderPadding = 16.dp
private val BadgeSize = 44.dp
private val ChevronSize = 24.dp
private val IconSize = 22.dp
private val HeaderGap = 14.dp
private val ContentPadding = 20.dp
private val DividerPadding = 20.dp
private val TitleSize = 17.sp
private val SubtitleSize = 14.sp
private const val EXPANDED_DESCRIPTION = "Expanded"
private const val COLLAPSED_DESCRIPTION = "Collapsed"
private const val OPEN_CHEVRON_DEGREES = 180f
private const val FADE_MILLIS = 250
private const val TURN_MILLIS = 200
private val PreviewPadding = 20.dp
private val PreviewLineSpacing = 12.dp
private val PreviewLines = persistentListOf(
    "1x  Burrata and basil pizza  $14.50",
    "2x  Garlic knots  $7.00",
    "1x  Lemon spritz  $4.50",
)

/** A card that opens on tap, or starts open with [initiallyExpanded], and shows the server [content] when open. */
@Composable
internal fun OrderCard(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    initiallyExpanded: Boolean = false,
    content: @Composable () -> Unit,
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape = CardShape)
            .background(color = ShowcaseCard)
            .border(width = HairlineWidth, color = ShowcaseHairline, shape = CardShape),
    ) {
        OrderCardHeader(
            title = title,
            subtitle = subtitle,
            expanded = expanded,
            onToggle = { expanded = !expanded },
        )
        if (expanded) {
            OrderCardContent(content = content)
        }
    }
}

@Composable
private fun OrderCardHeader(
    title: String,
    subtitle: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val turn = animateFloatAsState(
        targetValue = if (expanded) OPEN_CHEVRON_DEGREES else 0f,
        animationSpec = tween(durationMillis = TURN_MILLIS),
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics { stateDescription = if (expanded) EXPANDED_DESCRIPTION else COLLAPSED_DESCRIPTION }
            .padding(all = HeaderPadding),
        horizontalArrangement = Arrangement.spacedBy(space = HeaderGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(size = BadgeSize).background(color = ShowcaseAccentTint, shape = BadgeShape),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = rememberVectorPainter(image = ShowcaseIcons.Bag),
                contentDescription = null,
                modifier = Modifier.size(size = IconSize),
                colorFilter = ColorFilter.tint(color = ShowcaseAccent),
            )
        }
        Column(modifier = Modifier.weight(weight = 1f)) {
            BasicText(
                text = title,
                style = TextStyle(color = ShowcaseInk, fontSize = TitleSize, fontWeight = FontWeight.Bold),
            )
            BasicText(text = subtitle, style = TextStyle(color = ShowcaseMuted, fontSize = SubtitleSize))
        }
        Image(
            painter = rememberVectorPainter(image = ShowcaseIcons.ChevronDown),
            contentDescription = null,
            modifier = Modifier.size(size = ChevronSize).graphicsLayer { rotationZ = turn.value },
            colorFilter = ColorFilter.tint(color = ShowcaseMuted),
        )
    }
}

@Composable
private fun OrderCardContent(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val fade = remember { Animatable(initialValue = 0f) }
    LaunchedEffect(Unit) { fade.animateTo(targetValue = 1f, animationSpec = tween(durationMillis = FADE_MILLIS)) }
    Column(modifier = modifier.graphicsLayer { alpha = fade.value }) {
        Box(
            modifier = Modifier
                .padding(horizontal = DividerPadding)
                .fillMaxWidth()
                .height(height = HairlineWidth)
                .background(color = ShowcaseHairline),
        )
        Box(modifier = Modifier.padding(all = ContentPadding)) { content() }
    }
}

@PreviewLightDark
@Composable
private fun OrderCardPreview() {
    OrderCard(
        title = "Your order",
        subtitle = "4 items - $26.00",
        modifier = Modifier.padding(all = PreviewPadding),
        initiallyExpanded = true,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(space = PreviewLineSpacing)) {
            PreviewLines.forEach { line ->
                BasicText(text = line, style = TextStyle(color = ShowcaseInk, fontSize = SubtitleSize))
            }
        }
    }
}
