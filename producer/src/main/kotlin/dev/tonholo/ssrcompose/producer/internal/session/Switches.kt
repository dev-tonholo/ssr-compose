package dev.tonholo.ssrcompose.producer.internal.session

import dev.tonholo.ssrcompose.core.document.DocumentNode
import dev.tonholo.ssrcompose.core.document.IndexedDocument
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.producer.ProducerEvent
import kotlin.time.Duration
import kotlinx.coroutines.flow.MutableSharedFlow

private const val UNKNOWN_SWITCHER_REASON = "a switch for a switcher the screen does not have"
private const val UNKNOWN_VARIANT_REASON = "a variant the switcher does not have"

/**
 * Decides which switches of one conversation reach the open screen, each taking one unit of [budget]. Over the limit
 * the latest variant of each switcher is held, and all held ones are due together, for one unit, when a window
 * with a unit left starts. Only switchers of the latest frame sent are known. Not safe for concurrent use.
 */
internal class Switches(private val budget: TriggerBudget, private val events: MutableSharedFlow<ProducerEvent>) {
    private var latest: IndexedDocument? = null
    private val held = LinkedHashMap<Int, Int>()

    fun sending(document: IndexedDocument) {
        latest = document
        held.entries.removeAll { [switcher, variant] -> !has(switcher = switcher, variant = variant) }
    }

    fun clear() {
        latest = null
        held.clear()
    }

    fun receive(screen: SwitchableScreen?, message: ConsumerMessage.Switched) {
        if (screen == null) return
        val switcher = message.switcher
        val variant = message.variant
        when {
            variantsOf(switcher = switcher) == null -> refuse(screen = screen, reason = UNKNOWN_SWITCHER_REASON)
            !has(switcher = switcher, variant = variant) -> refuse(screen = screen, reason = UNKNOWN_VARIANT_REASON)
            budget.tryTake() -> {
                held.remove(key = switcher)
                screen.select(variants = mapOf(switcher to variant))
            }
            else -> held[switcher] = variant
        }
    }

    /** The time left until the held switches are due, or null when none is held. */
    fun untilDue(): Duration? = if (held.isEmpty()) null else budget.untilNextWindow()

    fun applyDue(screen: SwitchableScreen?) {
        if (held.isEmpty() || !budget.tryTake()) return
        screen?.select(variants = held.toMap())
        held.clear()
    }

    private fun has(switcher: Int, variant: Int): Boolean =
        variant in 0 until (variantsOf(switcher = switcher) ?: 0)

    private fun variantsOf(switcher: Int): Int? =
        (latest?.nodesById?.get(key = switcher) as? DocumentNode.Switcher)?.variants?.size

    private fun refuse(screen: SwitchableScreen, reason: String) {
        if (!budget.tryTake()) return
        events.tryEmit(value = ProducerEvent.MessageRefused(screen = screen.name, reason = reason))
    }
}
