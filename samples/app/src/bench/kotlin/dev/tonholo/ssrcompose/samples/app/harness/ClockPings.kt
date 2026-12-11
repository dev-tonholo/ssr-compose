package dev.tonholo.ssrcompose.samples.app.harness

import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

private const val CLOCK_PATH = "/clock"
private const val PING = "p"
private const val PING_COUNT = 20
private val PING_GAP = 40.milliseconds

/** Pings the sample server clock route at [serverUrl] and keeps what each round trip saw. */
internal suspend fun HttpClient.pingServerClock(serverUrl: String): List<ClockSample> {
    val session = webSocketSession(urlString = serverUrl.trimEnd('/') + CLOCK_PATH)
    try {
        return List(size = PING_COUNT) {
            val sentNanos = System.nanoTime()
            session.outgoing.send(Frame.Text(PING))
            val reply = session.incoming.receive()
            check(reply is Frame.Text) { "The clock route answered with a ${reply.frameType} frame, not text" }
            val receivedNanos = System.nanoTime()
            delay(PING_GAP)
            ClockSample(sentNanos = sentNanos, receivedNanos = receivedNanos, serverMillis = reply.readText().toLong())
        }
    } finally {
        session.close()
    }
}
