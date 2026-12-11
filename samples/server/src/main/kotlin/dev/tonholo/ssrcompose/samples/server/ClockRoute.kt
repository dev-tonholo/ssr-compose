package dev.tonholo.ssrcompose.samples.server

import io.ktor.server.routing.Route
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.Frame

internal const val CLOCK_PATH = "/clock"

/** Answers every frame with the server wall clock in milliseconds, so a client can line its clock up with this one. */
internal fun Route.clockWebSocket(path: String = CLOCK_PATH, now: () -> Long = ::serverClockMillis) {
    webSocket(path = path) {
        for (ping in incoming) {
            if (ping is Frame.Text || ping is Frame.Binary) outgoing.send(Frame.Text(now().toString()))
        }
    }
}
