package dev.tonholo.ssrcompose.samples.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import dev.tonholo.ssrcompose.consumer.SsrScreen
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.handshake.AppIdentity
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp

private const val HOME_SCREEN = "home"
private const val HOME_CATALOG_VERSION = "1"

/** Hosts the sample home screen and owns its WebSocket client. */
internal class MainActivity : ComponentActivity() {
    private val client = HttpClient(OkHttp) { installSampleWebSockets() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SampleScreen(modifier = Modifier.fillMaxSize()) {
                SsrScreen(
                    screen = HOME_SCREEN,
                    bindings = HomeBindings,
                    catalogVersion = CatalogVersion(value = HOME_CATALOG_VERSION),
                    connection = { client.openSampleConnection() },
                    app = AppIdentity(
                        version = BuildConfig.VERSION_NAME,
                        variant = BuildConfig.BUILD_TYPE,
                        flavor = BuildConfig.FLAVOR,
                    ),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        client.close()
    }
}
