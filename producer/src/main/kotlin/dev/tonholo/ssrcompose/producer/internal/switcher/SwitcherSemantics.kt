package dev.tonholo.ssrcompose.producer.internal.switcher

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics

internal class SwitcherToken

internal class SwitchTarget(val switcher: SwitcherToken, val variant: Int)

internal class SwitcherSemantics(
    val token: SwitcherToken,
    val variants: Int,
    val selected: () -> Int,
    val select: (variant: Int) -> Unit,
)

internal val SwitcherKey: SemanticsPropertyKey<SwitcherSemantics> = SemanticsPropertyKey(name = "Switcher")

internal val SwitchTargetKey: SemanticsPropertyKey<SwitchTarget> = SemanticsPropertyKey(name = "SwitchTarget")

internal val SwitcherVariantKey: SemanticsPropertyKey<Int> = SemanticsPropertyKey(name = "SwitcherVariant")

@Composable
internal fun SwitcherLayout(
    switcher: SwitcherSemantics,
    modifier: Modifier = Modifier,
    content: @Composable (variant: Int) -> Unit,
) {
    Layout(
        content = {
            repeat(times = switcher.variants) { variant ->
                key(variant) {
                    Box(modifier = Modifier.semantics { this[SwitcherVariantKey] = variant }) { content(variant) }
                }
            }
        },
        modifier = Modifier.semantics { this[SwitcherKey] = switcher }.then(modifier),
    ) { measurables, constraints ->
        val placeables = measurables.map { measurable -> measurable.measure(constraints = constraints) }
        val shown = placeables[switcher.selected()]
        layout(
            width = shown.width,
            height = shown.height,
            alignmentLines = baselinesOf(shown = shown, variants = placeables),
        ) {
            placeables.forEach { placeable -> placeable.place(x = 0, y = 0) }
        }
    }
}

/**
 * The baselines of a switcher, which would otherwise be a mix of those of all [variants]. A [shown] variant without
 * text stands with its bottom edge on the baseline when another variant has one.
 */
private fun baselinesOf(shown: Placeable, variants: List<Placeable>): Map<AlignmentLine, Int> =
    listOf(FirstBaseline, LastBaseline)
        .filter { line -> variants.any { variant -> variant[line] != AlignmentLine.Unspecified } }
        .associateWith { line -> if (shown[line] == AlignmentLine.Unspecified) shown.height else shown[line] }
