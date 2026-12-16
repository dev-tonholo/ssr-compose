package dev.tonholo.ssrcompose.samples.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.consumer.SsrScreen
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.handshake.AppIdentity
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp

private const val HOME_SCREEN = "home"
private const val HOME_CATALOG_VERSION = "1"
private const val SERVER_ONLY_SCREEN = "server-only"
private const val EMPTY_CATALOG_VERSION = "empty"
private val EmptyBindings = ComponentBindings {}

/** Hosts the sample screen and owns its WebSocket client. */
internal class MainActivity : ComponentActivity() {
    private val client = HttpClient(OkHttp) { installSampleWebSockets() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            when {
                BuildConfig.EMPTY_CATALOG -> HostedScreen(
                    screen = SERVER_ONLY_SCREEN,
                    bindings = EmptyBindings,
                    catalogVersion = EMPTY_CATALOG_VERSION,
                    modifier = Modifier.fillMaxSize().safeDrawingPadding(),
                )
                else -> SampleScreen(modifier = Modifier.fillMaxSize()) {
                    HostedScreen(
                        screen = HOME_SCREEN,
                        bindings = HomeBindings,
                        catalogVersion = HOME_CATALOG_VERSION,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }

    @Composable
    private fun HostedScreen(
        screen: String,
        bindings: ComponentBindings,
        catalogVersion: String,
        modifier: Modifier = Modifier,
    ) {
        SsrScreen(
            screen = screen,
            bindings = bindings,
            catalogVersion = CatalogVersion(value = catalogVersion),
            connection = { client.openSampleConnection() },
            app = AppIdentity(
                version = BuildConfig.VERSION_NAME,
                variant = BuildConfig.BUILD_TYPE,
                flavor = BuildConfig.FLAVOR,
            ),
            modifier = modifier,
        )
    }

    override fun onDestroy() {
        super.onDestroy()
        client.close()
    }
}
