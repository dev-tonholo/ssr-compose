package dev.tonholo.ssrcompose.core.testing

import dev.tonholo.ssrcompose.core.document.Click
import dev.tonholo.ssrcompose.core.document.NodeRole
import dev.tonholo.ssrcompose.core.message.ActionId
import kotlin.random.Random

private const val ONE_CLICK_IN = 3

/** Random clicks. A local one shows a variant of a switcher made before it. */
internal class RandomClicks(private val random: Random) {
    private val switchers = mutableListOf<Pair<Int, Int>>()

    fun forgetSwitchers() {
        switchers.clear()
    }

    fun switcherMade(id: Int, variants: Int) {
        switchers += id to variants
    }

    /** No click, one the producer answers, or one that shows a variant. */
    fun click(id: Int): Click? {
        if (random.nextInt(until = ONE_CLICK_IN) != 0) return null
        val local = switchers.randomOrNull(random = random)?.takeIf { random.nextBoolean() }
        return local?.let { [switcher, count] ->
            Click.Local(switcher = switcher, variant = random.nextInt(until = count))
        } ?: remoteClick(id = id)
    }
}

internal fun remoteClick(id: Int) = Click.Remote(action = ActionId(value = "act-$id"), role = NodeRole.Button)
