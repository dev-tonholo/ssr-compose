package dev.tonholo.ssrcompose.samples.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.tonholo.ssrcompose.consumer.ComponentBindings
import dev.tonholo.ssrcompose.consumer.ScreenProblem
import dev.tonholo.ssrcompose.consumer.SsrScreen
import dev.tonholo.ssrcompose.consumer.problem.ScreenProblemMessage
import dev.tonholo.ssrcompose.consumer.problem.ScreenProblemMessageDefaults
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.handshake.AppIdentity
import dev.tonholo.ssrcompose.samples.app.showcase.ShowcaseBackground
import dev.tonholo.ssrcompose.samples.app.showcase.ShowcaseBindings
import dev.tonholo.ssrcompose.samples.app.showcase.ShowcaseInk
import dev.tonholo.ssrcompose.samples.app.showcase.ShowcaseScreen
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp

private const val HOME_SCREEN = "home"
private const val HOME_CATALOG_VERSION = "1"
private const val SERVER_ONLY_SCREEN = "server-only"
private const val EMPTY_CATALOG_VERSION = "empty"
private const val DELIVERY_SCREEN = "delivery"
private const val SHOWCASE_CATALOG_VERSION = "showcase"

/** AndroidX's default dark scrim, which API 24 and 25 keep behind their light navigation buttons. */
private const val LEGACY_NAVIGATION_DARK_SCRIM: Int = 0x801B1B1B.toInt()
private val EmptyBindings = ComponentBindings {}

private enum class SampleScreenKind { HOME, EMPTY_CATALOG, SHOWCASE }

/** Hosts the sample screen and owns its WebSocket client. */
internal class MainActivity : ComponentActivity() {
    private val client = HttpClient(OkHttp) { installSampleWebSockets() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val kind = SampleScreenKind.valueOf(value = BuildConfig.SAMPLE_SCREEN)
        enableSystemBars(kind = kind)
        setContent {
            when (kind) {
                SampleScreenKind.EMPTY_CATALOG -> HostedScreen(
                    screen = SERVER_ONLY_SCREEN,
                    bindings = EmptyBindings,
                    catalogVersion = EMPTY_CATALOG_VERSION,
                    modifier = Modifier.fillMaxSize().safeDrawingPadding(),
                )
                SampleScreenKind.SHOWCASE -> ShowcaseScreen {
                    HostedScreen(
                        screen = DELIVERY_SCREEN,
                        bindings = ShowcaseBindings,
                        catalogVersion = SHOWCASE_CATALOG_VERSION,
                        modifier = Modifier.fillMaxSize(),
                        unavailable = { problem, retry ->
                            ScreenProblemMessage(
                                problem = problem,
                                retry = retry,
                                modifier = Modifier.fillMaxSize(),
                                colors = ScreenProblemMessageDefaults.colors(
                                    containerColor = ShowcaseBackground,
                                    contentColor = ShowcaseInk,
                                ),
                            )
                        },
                    )
                }
                SampleScreenKind.HOME -> SampleScreen(modifier = Modifier.fillMaxSize()) {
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

    private fun enableSystemBars(kind: SampleScreenKind) {
        if (kind == SampleScreenKind.SHOWCASE) {
            val statusBarStyle = SystemBarStyle.light(scrim = Color.TRANSPARENT, darkScrim = Color.TRANSPARENT)
            val navigationBarStyle = SystemBarStyle.light(
                scrim = Color.TRANSPARENT,
                darkScrim = LEGACY_NAVIGATION_DARK_SCRIM,
            )
            enableEdgeToEdge(statusBarStyle = statusBarStyle, navigationBarStyle = navigationBarStyle)
        } else {
            enableEdgeToEdge()
        }
    }

    @Composable
    private fun HostedScreen(
        screen: String,
        bindings: ComponentBindings,
        catalogVersion: String,
        modifier: Modifier = Modifier,
        unavailable: @Composable (problem: ScreenProblem, retry: () -> Unit) -> Unit = { problem, retry ->
            ScreenProblemMessage(problem = problem, retry = retry, modifier = Modifier.fillMaxSize())
        },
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
            unavailable = unavailable,
        )
    }

    override fun onDestroy() {
        super.onDestroy()
        client.close()
    }
}
