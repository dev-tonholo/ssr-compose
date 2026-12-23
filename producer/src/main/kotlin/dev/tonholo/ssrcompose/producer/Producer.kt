package dev.tonholo.ssrcompose.producer

import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.producer.internal.ProducerEnvironment
import dev.tonholo.ssrcompose.producer.internal.admission.Admission
import dev.tonholo.ssrcompose.producer.internal.font.PackagedFonts
import dev.tonholo.ssrcompose.producer.internal.registry.Registration
import dev.tonholo.ssrcompose.producer.internal.runtime.SkikoRuntime
import dev.tonholo.ssrcompose.producer.internal.runtime.TextEngineRuntime
import dev.tonholo.ssrcompose.producer.internal.session.ProducerSession
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

private const val EVENT_BUFFER_CAPACITY = 64
private val skikoRuntime = SkikoRuntime()
private val packagedFonts = PackagedFonts.loadedOn(runtime = TextEngineRuntime())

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
 * @throws IllegalArgumentException if registration or limit configuration is invalid, or a font version given to
 * [ProducerBuilder.fonts] is also packaged.
 * @throws IllegalStateException if the Skiko runtime or the layoutlib text engine cannot start, if a font bundle
 * packaged in the server's resources is broken, if more than one font versions index is on the class path, or if a
 * font given to [ProducerBuilder.fonts] cannot be used.
 */
public fun Producer(configure: ProducerBuilder.() -> Unit): Producer {
    skikoRuntime.check()
    return createProducer(fonts = packagedFonts, configure = configure)
}

/** Creates a producer with injected runtime startup checks. */
internal fun Producer(
    checkSkiko: () -> Unit,
    fonts: PackagedFonts = packagedFonts,
    configure: ProducerBuilder.() -> Unit,
): Producer {
    skikoRuntime.check(load = checkSkiko)
    return createProducer(fonts = fonts, configure = configure)
}

private fun createProducer(fonts: PackagedFonts, configure: ProducerBuilder.() -> Unit): Producer {
    val builder = ProducerBuilder().apply(configure)
    val registration = builder.build(packagedFontVersions = fonts.held().versions)
    val heldFonts = fonts.heldWith(given = builder.givenFonts)
    return DefaultProducer(
        registration = registration,
        limits = builder.limits,
        environment = ProducerEnvironment(textLayout = fonts.textLayoutOf(held = heldFonts), heldFonts = heldFonts),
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
