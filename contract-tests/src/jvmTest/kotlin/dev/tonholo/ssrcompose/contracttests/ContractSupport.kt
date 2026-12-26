package dev.tonholo.ssrcompose.contracttests

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.tonholo.ssrcompose.consumer.AppFonts
import dev.tonholo.ssrcompose.consumer.internal.device.DeviceValues
import dev.tonholo.ssrcompose.consumer.internal.device.ScreenSpace
import dev.tonholo.ssrcompose.consumer.internal.session.ConsumerSession
import dev.tonholo.ssrcompose.consumer.internal.session.PendingDocument
import dev.tonholo.ssrcompose.consumer.internal.session.SessionState
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.document.Viewport
import dev.tonholo.ssrcompose.core.handshake.AppIdentity
import dev.tonholo.ssrcompose.core.handshake.DeviceContext
import dev.tonholo.ssrcompose.core.handshake.FontScaleCurve
import dev.tonholo.ssrcompose.core.handshake.FontScalePoint
import dev.tonholo.ssrcompose.core.handshake.LayoutDirection
import dev.tonholo.ssrcompose.core.handshake.Theme
import dev.tonholo.ssrcompose.core.message.MessageCodec
import dev.tonholo.ssrcompose.core.testing.InMemoryConnection
import dev.tonholo.ssrcompose.producer.Producer
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.time.TimeSource
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal val CODEC = MessageCodec.cbor()
internal const val HOME = "home"
internal const val CATALOG = "1"
internal const val APP_VERSION = "1"
internal const val APP_VARIANT = "contract-test"
private const val LANGUAGE = "en"
private const val FONT_SCALE = 1f
private const val FONT_SCALE_SAMPLE_SP = 1f
private const val VIEWPORT_WIDTH_PX = 2057
private const val VIEWPORT_HEIGHT_PX = 4217
private const val DENSITY = 5f

internal fun producer(content: @Composable () -> Unit) = Producer {
    catalog(version = CATALOG) {
        screen(name = HOME, content = content)
    }
}

/**
 * Serves [producer] to a real [ConsumerSession] over an in-memory pair, then runs [verify]. [serverSide] wraps the
 * producer's end, [clientSide] wraps the consumer's end, [clock] paces the consumer's reports, the device lays out
 * in [layoutDirection], and [fonts] are the app's own.
 */
internal suspend fun withSession(
    producer: Producer,
    clock: TimeSource = TimeSource.Monotonic,
    layoutDirection: LayoutDirection = LayoutDirection.Ltr,
    serverSide: (Connection) -> Connection = { connection -> connection },
    clientSide: (Connection) -> Connection = { connection -> connection },
    screenSpace: ScreenSpace = FakeScreenSpace(),
    fonts: () -> AppFonts? = { null },
    verify: suspend (ConsumerSession) -> Unit,
) = coroutineScope {
    [val server, val client] = InMemoryConnection.pair()
    val session = ConsumerSession(
        screen = HOME,
        catalogVersion = CatalogVersion(value = CATALOG),
        app = AppIdentity(version = APP_VERSION, variant = APP_VARIANT),
        deviceValues = FakeDeviceValues(layoutDirection = layoutDirection),
        screenSpace = screenSpace,
        openConnection = { clientSide(client) },
        codec = CODEC,
        decodingContext = EmptyCoroutineContext,
        fonts = fonts,
        mainContext = EmptyCoroutineContext,
        clock = clock,
    )
    val serving = launch { producer.serve(connection = serverSide(server)) }
    val consuming = launch { session.run() }
    try {
        verify(session)
    } finally {
        withContext(context = NonCancellable) { serving.cancelAndJoin() }
        consuming.cancel()
        client.close()
        server.close()
    }
}

internal suspend fun ConsumerSession.awaitShown() = state.first { it != SessionState.Connecting }.let { result ->
    assertIs<SessionState.Showing>(value = result, message = result.toString())
}

internal suspend fun ConsumerSession.awaitShownAfter(revision: Long): SessionState.Showing =
    state.first { current -> current is SessionState.Showing && current.revision > revision }
        .let { result -> assertIs<SessionState.Showing>(value = result) }

internal suspend fun ConsumerSession.awaitPending(): PendingDocument =
    state.combine(flow = pendingDocument) { current, pending -> current to pending }
        .first { [current, pending] -> current != SessionState.Connecting || pending != null }
        .let { [current, pending] ->
            assertEquals(expected = SessionState.Connecting, actual = current)
            assertNotNull(actual = pending)
        }

internal class FakeScreenSpace : ScreenSpace {
    override val current = Viewport(width = VIEWPORT_WIDTH_PX / DENSITY, height = VIEWPORT_HEIGHT_PX / DENSITY)
    override var room: Viewport by mutableStateOf(value = current)
}

private class FakeDeviceValues(layoutDirection: LayoutDirection) : DeviceValues {
    override val current = DeviceContext(
        density = DENSITY,
        screenWidthPx = VIEWPORT_WIDTH_PX,
        screenHeightPx = VIEWPORT_HEIGHT_PX,
        theme = Theme.Light,
        language = LANGUAGE,
        fontScale = FONT_SCALE,
        fontScaleCurve = FontScaleCurve(
            points = listOf(FontScalePoint(sp = FONT_SCALE_SAMPLE_SP, dp = FONT_SCALE_SAMPLE_SP * FONT_SCALE)),
        ),
        layoutDirection = layoutDirection,
    )
}
