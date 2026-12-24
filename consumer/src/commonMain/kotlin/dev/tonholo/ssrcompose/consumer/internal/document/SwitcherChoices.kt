package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import dev.tonholo.ssrcompose.core.document.DocumentNode

private const val NO_CHOICE = -1

/** The variant the user chose in each switcher of a screen. Null when nothing lets the user choose. */
internal val LocalSwitcherChoices = staticCompositionLocalOf<SwitcherChoices?> { null }

/** Holds the choices by switcher node id, so they stay across documents. Use it on the main thread only. */
@Stable
internal class SwitcherChoices {
    private val chosen = HashMap<Int, MutableIntState>()

    /** The variant of [node] to show: the user's choice when [node] has that variant, else the one it selects. */
    fun variantOf(node: DocumentNode.Switcher): Int =
        chosenOr(switcher = node.id, selected = node.selected, variantCount = node.variants.size)

    /** As [variantOf], for a switcher known by [switcher] alone. */
    fun variantOf(switcher: SwitcherKey): Int =
        chosenOr(switcher = switcher.id, selected = switcher.selected, variantCount = switcher.variantCount)

    fun choose(switcher: Int, variant: Int) {
        stateOf(switcher = switcher).intValue = variant
    }

    /** Drops the choice of each switcher that is not in [switchers]. */
    fun keepOnly(switchers: Set<Int>) {
        (chosen.keys - switchers).forEach { switcher -> chosen.remove(key = switcher)?.intValue = NO_CHOICE }
    }

    private fun chosenOr(switcher: Int, selected: Int, variantCount: Int): Int =
        stateOf(switcher = switcher).intValue.takeIf { it >= 0 && it < variantCount } ?: selected

    private fun stateOf(switcher: Int): MutableIntState =
        chosen.getOrPut(key = switcher) { mutableIntStateOf(value = NO_CHOICE) }
}
