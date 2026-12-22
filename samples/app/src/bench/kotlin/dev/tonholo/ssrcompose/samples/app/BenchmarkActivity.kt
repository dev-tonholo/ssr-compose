package dev.tonholo.ssrcompose.samples.app

import android.os.Bundle
import android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import dev.tonholo.ssrcompose.consumer.SsrScreen
import dev.tonholo.ssrcompose.core.catalog.CatalogVersion
import dev.tonholo.ssrcompose.core.handshake.AppIdentity
import dev.tonholo.ssrcompose.samples.app.harness.BenchmarkPlan
import dev.tonholo.ssrcompose.samples.app.harness.BenchmarkRun
import dev.tonholo.ssrcompose.samples.app.harness.BenchmarkTools
import dev.tonholo.ssrcompose.samples.app.harness.CountingConnection
import dev.tonholo.ssrcompose.samples.app.harness.FirstScreenTimer
import dev.tonholo.ssrcompose.samples.app.harness.FrameRecorder
import dev.tonholo.ssrcompose.samples.app.harness.IntentExtras
import dev.tonholo.ssrcompose.samples.app.harness.TickLatencies
import dev.tonholo.ssrcompose.samples.app.harness.WireCounters
import dev.tonholo.ssrcompose.samples.app.harness.pingServerClock
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val HOME_CATALOG_VERSION = "1"

/** Shows the screen the intent names, counts what crosses the connection and runs [BenchmarkRun] on it. */
internal class BenchmarkActivity : ComponentActivity() {
    private val client = HttpClient(OkHttp) { installSampleWebSockets() }
    private val wire = WireCounters()
    private val plan by lazy { BenchmarkPlan.from(extras = IntentExtras.of(intent = intent)) }
    private val ticks by lazy { TickLatencies(keepsEach = !plan.memoryOnly) }
    private val firstScreen = FirstScreenTimer()
    private val frames by lazy {
        FrameRecorder(window = window, keepsEach = !plan.memoryOnly, vsyncFrames = firstScreen::onFrame)
    }
    private val scope = CoroutineScope(Dispatchers.Default)
    private val bindings = homeBindings(
        tickerModifier = { count ->
            Modifier.drawWithContent {
                drawContent()
                ticks.onDrawn(count = count)
                firstScreen.onDrawn(frameMillis = window.decorView.drawingTime)
            }
        },
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(FLAG_KEEP_SCREEN_ON)
        setContent {
            SampleScreen(modifier = Modifier.fillMaxSize()) {
                SsrScreen(
                    screen = plan.screen,
                    bindings = bindings,
                    catalogVersion = CatalogVersion(value = HOME_CATALOG_VERSION),
                    connection = {
                        firstScreen.onConnecting()
                        CountingConnection(delegate = client.openSampleConnection(), counters = wire)
                    },
                    app = AppIdentity(
                        version = BuildConfig.VERSION_NAME,
                        variant = BuildConfig.BUILD_TYPE,
                        flavor = BuildConfig.FLAVOR,
                    ),
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        startBenchmark()
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
        frames.stop()
        client.close()
    }

    private fun startBenchmark() {
        frames.start()
        val tools = BenchmarkTools(
            frames = frames,
            ticks = ticks,
            firstScreen = firstScreen,
            wire = wire,
            clockSamples = { client.pingServerClock(serverUrl = BuildConfig.SAMPLE_SERVER_URL) },
        )
        val directory = checkNotNull(getExternalFilesDir(null)) { "The app has no external files folder" }
        scope.launch {
            try {
                BenchmarkRun(plan = plan, tools = tools, directory = directory).run()
            } finally {
                withContext(NonCancellable + Dispatchers.Main) { window.clearFlags(FLAG_KEEP_SCREEN_ON) }
            }
        }
    }
}
