package dev.tonholo.ssrcompose.samples.app.showcase

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

private val SegmentGap = 6.dp
private val LabelGap = 8.dp
private val StackedGap = 12.dp
private val StackedSegmentWidth = 48.dp
private val BarHeight = 6.dp
private val BarShape = RoundedCornerShape(size = 3.dp)
private val LabelSize = 12.sp
private const val WORD_SEPARATOR = " "
private const val PREVIEW_STEP = 3
private val WidestLabelStyle = TextStyle(fontSize = LabelSize, fontWeight = FontWeight.Bold)
private val PreviewPadding = 20.dp

/**
 * One segment for each of [labels], filling with animation up to [step], with the label of each stage next to its
 * segment. The labels sit in a row under their segments. When the widest word of a label does not fit its share of
 * the row, each stage takes its own line instead, so no label is cut or split inside a word.
 */
@Composable
internal fun DeliverySteps(labels: ImmutableList<String>, step: Int, modifier: Modifier = Modifier) {
    val reached = rememberGlidingFraction(target = step.toFloat())
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        if (rememberLabelsNeedStacking(labels = labels, rowWidth = maxWidth)) {
            StackedSteps(labels = labels, step = step, reached = reached)
        } else {
            RowSteps(labels = labels, step = step, reached = reached)
        }
    }
}

@Composable
private fun RowSteps(
    labels: ImmutableList<String>,
    step: Int,
    reached: Animatable<Float, *>,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(space = SegmentGap),
    ) {
        labels.forEachIndexed { index, label ->
            Column(
                modifier = Modifier.weight(weight = 1f),
                verticalArrangement = Arrangement.spacedBy(space = LabelGap),
            ) {
                StepSegment(index = index, reached = reached, modifier = Modifier.fillMaxWidth())
                StepLabel(label = label, index = index, step = step)
            }
        }
    }
}

@Composable
private fun StackedSteps(
    labels: ImmutableList<String>,
    step: Int,
    reached: Animatable<Float, *>,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(space = StackedGap)) {
        labels.forEachIndexed { index, label ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(space = LabelGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StepSegment(index = index, reached = reached, modifier = Modifier.width(width = StackedSegmentWidth))
                StepLabel(label = label, index = index, step = step, modifier = Modifier.weight(weight = 1f))
            }
        }
    }
}

@Composable
private fun StepSegment(index: Int, reached: Animatable<Float, *>, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .height(height = BarHeight)
            .clip(shape = BarShape)
            .background(color = ShowcaseTrack)
            .drawBehind {
                val fill = (reached.value - index).coerceIn(minimumValue = 0f, maximumValue = 1f)
                drawRect(color = ShowcaseAccent, size = Size(width = size.width * fill, height = size.height))
            },
    )
}

@Composable
private fun StepLabel(label: String, index: Int, step: Int, modifier: Modifier = Modifier) {
    BasicText(
        text = label,
        modifier = modifier.semantics { selected = index == step - 1 },
        style = TextStyle(
            color = if (index < step) ShowcaseInk else ShowcaseMuted,
            fontSize = LabelSize,
            fontWeight = if (index == step - 1) FontWeight.Bold else FontWeight.Normal,
        ),
    )
}

@Composable
private fun rememberLabelsNeedStacking(labels: ImmutableList<String>, rowWidth: Dp): Boolean {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(labels, rowWidth, measurer, density) {
        val share = (rowWidth - SegmentGap * (labels.size - 1)) / labels.size
        with(density) { widestWordWidth(labels = labels, measurer = measurer) > share.toPx() }
    }
}

private fun Density.widestWordWidth(labels: ImmutableList<String>, measurer: TextMeasurer): Int =
    labels.flatMap { it.split(WORD_SEPARATOR) }.maxOfOrNull { word ->
        measurer.measure(text = word, style = WidestLabelStyle, density = this).size.width
    } ?: 0

@PreviewLightDark
@Composable
private fun DeliveryStepsPreview() {
    DeliverySteps(
        labels = persistentListOf("Preparing", "Picked up", "On the way", "Delivered"),
        step = PREVIEW_STEP,
        modifier = Modifier.padding(all = PreviewPadding),
    )
}
