package dev.tonholo.ssrcompose.consumer.internal.session

import dev.tonholo.ssrcompose.core.document.Measurement
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay

/** The shortest time between two report messages, which keeps them at 20 per second at most. */
private val REPORT_INTERVAL = 50.milliseconds

/** The measurements waiting to be sent, the latest one of each component. Use it on the main thread. */
internal class ReportQueue {
    private var revision = 0L
    private val waiting = LinkedHashMap<Int, Measurement>()
    private val added = Channel<Unit>(capacity = Channel.CONFLATED)

    fun add(revision: Long, components: List<Measurement>) {
        this.revision = revision
        components.forEach { measurement -> waiting[measurement.id] = measurement }
        added.trySend(element = Unit)
    }

    fun clear() = waiting.clear()

    /** Sends what is waiting in one message, then holds back what arrives for [REPORT_INTERVAL]. */
    suspend fun sendPaced(send: suspend (ConsumerMessage.ComponentMeasured) -> Unit): Nothing {
        while (true) {
            send(take())
            delay(duration = REPORT_INTERVAL)
        }
    }

    private suspend fun take(): ConsumerMessage.ComponentMeasured {
        while (waiting.isEmpty()) added.receive()
        val message = ConsumerMessage.ComponentMeasured(revision = revision, components = waiting.values.toList())
        waiting.clear()
        return message
    }
}
