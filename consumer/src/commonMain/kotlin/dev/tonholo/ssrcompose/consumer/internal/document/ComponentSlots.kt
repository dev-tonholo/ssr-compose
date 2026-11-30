package dev.tonholo.ssrcompose.consumer.internal.document

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import dev.tonholo.ssrcompose.core.document.SlotContent
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.fetchAndIncrement

@OptIn(ExperimentalAtomicApi::class)
private val composedCopies = AtomicLong(value = 0L)

/** The slots of component [componentId], as its binding's scope reaches them. */
internal class ComponentSlots(val componentId: Int, host: SlotHost) {
    private val contents = mutableStateMapOf<String, SlotContent>()
    private val composables = HashMap<String, @Composable () -> Unit>()

    var host: SlotHost by mutableStateOf(value = host)
        private set

    fun contentOf(name: String): SlotContent? = contents[name]

    /** The composable of the slot [name], the same one for as long as the slot is given. */
    fun composableOf(name: String): @Composable () -> Unit =
        composables.getOrPut(key = name) { slotComposable(name = name, slots = this) }

    /** A copy of the slot [slot] that is newer than every copy made before it, by any holder. */
    @OptIn(ExperimentalAtomicApi::class)
    fun newCopy(slot: String): SlotCopy =
        SlotCopy(componentId = componentId, slot = slot, compositionOrder = composedCopies.fetchAndIncrement())

    /** Sets the latest contents and host, without subscribing the caller to them. */
    fun update(next: Map<String, SlotContent>, host: SlotHost) {
        Snapshot.withoutReadObservation {
            contents.keys.retainAll { name -> name in next }
            composables.keys.retainAll { name -> name in next }
            next.forEach { (name, content) ->
                if (contents[name] !== content) contents[name] = content
            }
            this.host = host
        }
    }
}
