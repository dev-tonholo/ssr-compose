package dev.tonholo.ssrcompose.consumer.internal.session

import androidx.annotation.MainThread
import dev.tonholo.ssrcompose.core.message.ConsumerMessage

/** The answer to the latest refused patch, until it leaves. [onDue] is called when one waits. */
@MainThread
internal class PatchRefusal(private val onDue: () -> Unit) {
    private var waiting: ConsumerMessage.PatchNotApplied? = null

    val isDue: Boolean get() = waiting != null

    fun put(revision: Long) {
        waiting = ConsumerMessage.PatchNotApplied(revision = revision)
        onDue()
    }

    /** The message that leaves now. Ask [isDue] first. */
    fun take(): ConsumerMessage.PatchNotApplied = checkNotNull(value = waiting).also { waiting = null }

    fun drop() {
        waiting = null
    }
}
