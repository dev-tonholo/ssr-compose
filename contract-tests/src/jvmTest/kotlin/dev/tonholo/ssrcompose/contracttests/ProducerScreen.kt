package dev.tonholo.ssrcompose.contracttests

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.consumer.SsrScreen
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.connection.Connection
import dev.tonholo.ssrcompose.core.handshake.AppIdentity
import dev.tonholo.ssrcompose.core.testing.InMemoryConnection
import dev.tonholo.ssrcompose.producer.Producer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext

private const val SCENE_WIDTH_PX = 400
private const val SCENE_HEIGHT_PX = 800
private const val SCENE_DENSITY = 1f

/**
 * Serves [producer] to an [SsrScreen] with [bindings] that is drawn in a desktop scene, and runs [block] on it.
 * [serverSide] wraps the producer's end. The producer and the decoding of messages work on real threads, and the
 * screen on the test's thread.
 * The main dispatcher is reset only after all work of the scene and of the producer has finished.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun runProducerScreen(
    producer: Producer,
    bindings: ComponentBindings,
    serverSide: (Connection) -> RecordingConnection,
    block: suspend (ProducerScreen) -> Unit,
) = runTest {
    [val server, val client] = InMemoryConnection.pair()
    val recording = serverSide(server)
    val appSide = ConnectionLeftOpen(delegate = client)
    val dispatcher = CountingDispatcher(delegate = StandardTestDispatcher(scheduler = testScheduler))
    var sceneJob: Job? = null
    Dispatchers.setMain(dispatcher = dispatcher)
    val serving = launch(context = Dispatchers.Default) { producer.serve(connection = recording) }
    try {
        ImageComposeScene(
            width = SCENE_WIDTH_PX,
            height = SCENE_HEIGHT_PX,
            density = Density(density = SCENE_DENSITY),
            coroutineContext = dispatcher,
        ).use { scene ->
            scene.setContent {
                ReportRootJobEffect { job -> sceneJob = job }
                SsrScreen(
                    screen = HOME,
                    bindings = bindings,
                    catalogVersion = CatalogVersion(value = CATALOG),
                    connection = { appSide },
                    app = AppIdentity(version = APP_VERSION, variant = APP_VARIANT),
                )
            }
            block(ProducerScreen(scene = scene, posted = dispatcher.posted, recording = recording))
        }
    } finally {
        withContext(context = NonCancellable) { serving.cancelAndJoin() }
        client.close()
        server.close()
        runCurrent()
        withContext(context = NonCancellable) {
            sceneJob?.cancelAndJoin()
            Dispatchers.resetMain()
        }
    }
}

/** Ignores the app's close, so a producer that is still sending never meets a closed connection. */
private class ConnectionLeftOpen(delegate: Connection) : Connection by delegate {
    override fun close() = Unit
}

/** Reports the job that every effect of this composition descends from. */
@OptIn(ExperimentalCoroutinesApi::class)
@Composable
private fun ReportRootJobEffect(report: (Job) -> Unit) {
    val scope = rememberCoroutineScope()
    SideEffect { report(generateSequence(seed = scope.coroutineContext.job) { job -> job.parent }.last()) }
}

/** A screen that a producer serves, drawn in [scene]. [posted] counts the work given to the main thread. */
internal class ProducerScreen(
    val scene: ImageComposeScene,
    private val posted: StateFlow<Int>,
    private val recording: RecordingConnection,
) {
    /** Draws a frame now, and again after each work of the main thread or recorded message, until [done] holds. */
    suspend fun drawUntil(done: () -> Boolean) {
        combine(posted, recording.recorded) { _, _ ->
            scene.render().close()
            done()
        }.first { finished -> finished }
    }
}
