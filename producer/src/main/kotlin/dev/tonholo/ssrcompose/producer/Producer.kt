package dev.tonholo.ssrcompose.producer

import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.producer.internal.ProducerEnvironment
import dev.tonholo.ssrcompose.producer.internal.admission.Admission
import dev.tonholo.ssrcompose.producer.internal.registry.Registration
import dev.tonholo.ssrcompose.producer.internal.runtime.SkikoRuntime
import dev.tonholo.ssrcompose.producer.internal.session.ProducerSession
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

private const val EVENT_BUFFER_CAPACITY = 64
private val skikoRuntime = SkikoRuntime()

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
 * @throws IllegalStateException if the Skiko runtime cannot be loaded.
 */
public fun Producer(configure: ProducerBuilder.() -> Unit): Producer {
    skikoRuntime.check()
    return createProducer(configure = configure)
}

/** Creates a producer with an injected native runtime check. */
internal fun Producer(checkSkiko: () -> Unit, configure: ProducerBuilder.() -> Unit): Producer {
    skikoRuntime.check(load = checkSkiko)
    return createProducer(configure = configure)
}

private fun createProducer(configure: ProducerBuilder.() -> Unit): Producer {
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
