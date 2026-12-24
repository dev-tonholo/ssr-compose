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
        stateOf(switcher = node.id).intValue.takeIf { it in node.variants.indices } ?: node.selected

    fun choose(switcher: Int, variant: Int) {
        stateOf(switcher = switcher).intValue = variant
    }

    /** Drops the choice of each switcher that is not in [switchers]. */
    fun keepOnly(switchers: Set<Int>) {
        (chosen.keys - switchers).forEach { switcher -> chosen.remove(switcher)?.intValue = NO_CHOICE }
    }

    private fun stateOf(switcher: Int): MutableIntState = chosen.getOrPut(switcher) { mutableIntStateOf(NO_CHOICE) }
}
