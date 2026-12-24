package dev.tonholo.ssrcompose.producer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import dev.tonholo.ssrcompose.core.document.SWITCHER_VARIANT_COUNT
import dev.tonholo.ssrcompose.producer.internal.switcher.SwitcherLayout
import dev.tonholo.ssrcompose.producer.internal.switcher.SwitcherSemantics

/**
 * Shows one of [variants] looks of a region, and keeps the state of the hidden ones. A variant cannot hold an app
 * component. The [modifier] may size, pad and align it; put anything else on a `Box` around it.
 *
 * @param initial the variant shown first.
 * @throws IllegalArgumentException when [variants] is not from 2 to 16, or [initial] is not one of them.
 */
@Composable
public fun LocalSwitcher(
    variants: Int,
    modifier: Modifier = Modifier,
    initial: Int = 0,
    content: @Composable LocalSwitcherScope.(variant: Int) -> Unit,
) {
    require(variants in SWITCHER_VARIANT_COUNT) {
        "A LocalSwitcher has $SWITCHER_VARIANT_COUNT variants, was $variants"
    }
    require(initial in 0 until variants) { "The initial variant $initial is not one of the $variants variants" }
    val selected = remember { mutableIntStateOf(value = initial) }
    val switcher = remember(variants) {
        SwitcherSemantics(
            variants = variants,
            selected = { selected.intValue.coerceAtMost(maximumValue = variants - 1) },
            select = { variant -> selected.intValue = variant },
        )
    }
    SwitcherLayout(switcher = switcher, modifier = modifier) { variant -> SwitcherScope.content(variant) }
}

/** What the content of a [LocalSwitcher] can use. */
public interface LocalSwitcherScope

private object SwitcherScope : LocalSwitcherScope
