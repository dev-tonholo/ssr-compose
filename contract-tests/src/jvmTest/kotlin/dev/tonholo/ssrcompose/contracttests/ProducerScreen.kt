package dev.tonholo.ssrcompose.contracttests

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
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

private const val SCENE_WIDTH_PX = 400
private const val SCENE_HEIGHT_PX = 800
private const val SCENE_DENSITY = 1f

/**
 * Serves [producer] to an [SsrScreen] with [bindings] that is drawn in a desktop scene, on the main dispatcher, and
 * returns what [block] returns. [serverSide] wraps the producer's end.
 */
internal fun <T> runProducerScreen(
    producer: Producer,
    bindings: ComponentBindings,
    serverSide: (Connection) -> Connection,
    block: suspend (ImageComposeScene) -> T,
): T = runBlocking(context = Dispatchers.Main) {
    [val server, val client] = InMemoryConnection.pair()
    val producerEnd = serverSide(server)
    val serving = launch(context = Dispatchers.Default) { producer.serve(connection = producerEnd) }
    try {
        ImageComposeScene(
            width = SCENE_WIDTH_PX,
            height = SCENE_HEIGHT_PX,
            density = Density(density = SCENE_DENSITY),
            coroutineContext = coroutineContext,
        ).use { scene ->
            scene.setContent {
                SsrScreen(
                    screen = HOME,
                    bindings = bindings,
                    catalogVersion = CatalogVersion(value = CATALOG),
                    connection = { client },
                    app = AppIdentity(version = "1", variant = "contract-test"),
                )
            }
            block(scene)
        }
    } finally {
        client.close()
        serving.cancel()
        server.close()
    }
}
