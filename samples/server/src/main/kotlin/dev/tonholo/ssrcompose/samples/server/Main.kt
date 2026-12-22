package dev.tonholo.ssrcompose.samples.server

import dev.tonholo.ssrcompose.core.annotation.InternalSsrComposeApi
import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.producer.Producer
import dev.tonholo.ssrcompose.producer.ProducerLimits
import dev.tonholo.ssrcompose.samples.server.bridge.v1.CATALOG_VERSION
import dev.tonholo.ssrcompose.samples.server.screen.emptyCatalog
import dev.tonholo.ssrcompose.samples.server.screen.showcaseCatalog
import io.ktor.server.application.ServerReady
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.routing.Route
import io.ktor.server.routing.routing
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.webSocket
import kotlin.time.Duration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.job

private const val HOME = "home"

/** Most messages of one socket that wait in Ktor's queues. Not counted: one in hand per stage and socket buffers. */
private const val MAX_UNREAD_FRAMES = 16

/** Ktor queues a received message in the WebSocket reader, then in the raw session, then in the default session. */
private const val KTOR_FRAME_QUEUES = 3

fun main() {
    @OptIn(InternalSsrComposeApi::class)
    startSampleTextEngine()
    val address = sampleServerAddress(System::getenv)
    val networkDelay = sampleNetworkDelay(System::getenv)
    val limits = ProducerLimits()
    val producer = sampleProducer(limits = limits)
    val server = embeddedServer(factory = Netty, host = address.host, port = address.port) {
        install(WebSockets) {
            maxFrameSize = limits.documentBytes.toLong()
            channels { incoming = bounded(capacity = MAX_UNREAD_FRAMES / KTOR_FRAME_QUEUES) }
        }
        printProducerEvents(producer = producer)
        routing {
            sampleSessions(networkDelay = networkDelay, serve = producer::serveSampleConnection)
            clockWebSocket()
        }
    }
    server.monitor.subscribe(ServerReady) {
        println("Sample server listening on ${address.host}:${address.port}")
    }
    server.start(wait = true)
}

internal fun Route.sampleSessions(
    networkDelay: Duration,
    time: NetworkTime = NetworkTime(),
    serve: suspend (Connection) -> Unit,
) {
    webSocket(path = "/") {
        val connection = WebSocketConnection(session = this)
        serveOverDelayedNetwork(connection = connection, delay = networkDelay, time = time, serve = serve)
    }
}

internal fun sampleProducer(
    limits: ProducerLimits = ProducerLimits(),
    waitForTick: suspend (Duration) -> Unit = { delay(it) },
) = Producer {
    this.limits = limits
    catalog(version = CATALOG_VERSION) {
        screen(name = HOME) { HomeScreenV1() }
        probeScreens()
    }
    emptyCatalog(waitForTick = waitForTick)
    showcaseCatalog(waitForTick = waitForTick)
}

internal suspend fun Producer.serveSampleConnection(connection: Connection, log: (String) -> Unit = ::println) =
    coroutineScope {
        coroutineContext.job.invokeOnCompletion { cause ->
            log(
                when (cause) {
                    null -> "WebSocket session ended"
                    is CancellationException -> "WebSocket session cancelled"
                    else -> "WebSocket session failed (${cause.javaClass.name})"
                },
            )
        }
        connection.use { serve(connection = it) }
    }
