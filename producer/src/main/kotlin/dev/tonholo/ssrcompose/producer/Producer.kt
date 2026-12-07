package dev.tonholo.ssrcompose.producer

import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.producer.internal.ProducerEnvironment
import dev.tonholo.ssrcompose.producer.internal.admission.Admission
import dev.tonholo.ssrcompose.producer.internal.registry.Registration
import dev.tonholo.ssrcompose.producer.internal.session.ProducerSession
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

private const val EVENT_BUFFER_CAPACITY = 64

/**
 * Serves Compose screens to consumer apps over [Connection] sessions.
 */
public interface Producer {
    /**
     * Session events, with no replay. The buffer holds 64 events and drops the oldest when full.
     * Events emitted without collectors are lost.
     */
    public val events: Flow<ProducerEvent>

    /**
     * Runs one session until refusal or the end of input. The caller owns and closes [connection].
     * Rethrows any failure, including failures from [connection].
     */
    public suspend fun serve(connection: Connection)
}

/**
 * Creates a [Producer] configured by [configure].
 *
 * @throws IllegalArgumentException if registration or limit configuration is invalid.
 */
public fun Producer(configure: ProducerBuilder.() -> Unit): Producer {
    val builder = ProducerBuilder().apply(configure)
    return DefaultProducer(
        registration = builder.build(),
        limits = builder.limits,
        environment = ProducerEnvironment(),
    )
}

internal class DefaultProducer(
    val registration: Registration,
    val limits: ProducerLimits,
    private val environment: ProducerEnvironment,
) : Producer {
    private val eventBuffer = MutableSharedFlow<ProducerEvent>(
        extraBufferCapacity = EVENT_BUFFER_CAPACITY,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    override val events: Flow<ProducerEvent> = eventBuffer.asSharedFlow()

    private val admission = Admission(
        registration = registration,
        codecs = environment.codecs,
    )

    override suspend fun serve(connection: Connection) {
        val session = ProducerSession(
            admission = admission,
            screens = registration.screens,
            events = eventBuffer,
            environment = environment,
            limits = limits,
        )
        session.serve(connection = connection)
    }
}
