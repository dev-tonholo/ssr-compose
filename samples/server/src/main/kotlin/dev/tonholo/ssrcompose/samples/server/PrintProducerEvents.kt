package dev.tonholo.ssrcompose.samples.server

import dev.tonholo.ssrcompose.producer.Producer
import dev.tonholo.ssrcompose.producer.ProducerEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Prints producer event types and safe details for the lifetime of the server. */
internal fun CoroutineScope.printProducerEvents(producer: Producer) {
    val observer = CoroutineScope(context = coroutineContext + SupervisorJob(parent = coroutineContext[Job]))
    observer.launch(start = CoroutineStart.UNDISPATCHED) {
        producer.events.collect { event -> println(event.printable()) }
    }
}

internal fun ProducerEvent.printable() = when (this) {
    is ProducerEvent.Refused -> "Refused(kind=$kind)"
    is ProducerEvent.ActionFailed -> "ActionFailed(cause=${cause.javaClass.name})"
    is ProducerEvent.ScreenStopped -> "ScreenStopped(cause=${cause.javaClass.name})"
    is ProducerEvent.SceneThreadHeld -> "SceneThreadHeld(heldFor=$heldFor)"
    else -> javaClass.simpleName
}
