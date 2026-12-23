package dev.tonholo.ssrcompose.producer.testing

import androidx.compose.runtime.Composable
import dev.tonholo.ssrcompose.producer.ConsumerFonts
import dev.tonholo.ssrcompose.producer.internal.LiveScreen
import dev.tonholo.ssrcompose.producer.internal.SnapshotNotifier
import dev.tonholo.ssrcompose.producer.internal.measuring.MeasuringObserver
import dev.tonholo.ssrcompose.producer.internal.measuring.SendWindow
import dev.tonholo.ssrcompose.producer.internal.scene.FrameTimeSource
import dev.tonholo.ssrcompose.producer.internal.scene.SceneSetup
import dev.tonholo.ssrcompose.producer.internal.text.ScaledTextScene
import kotlin.time.TimeSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope

private const val DEFAULT_MEASURING_ROUNDS = 4

/** A window no test fills, for tests about something other than the window. */
internal fun unboundedWindow(): SendWindow = SendWindow(framesInFlight = Int.MAX_VALUE)

/** Test-only configuration for [testLiveScreen]. */
internal data class LiveScreenTestOptions(
    val frameTime: FrameTimeSource = FrameTimeSource.Monotonic,
    val measuringObserver: MeasuringObserver = FakeMeasuringObserver(),
    val measuringRounds: Int = DEFAULT_MEASURING_ROUNDS,
    val clock: TimeSource? = null,
    val window: SendWindow = unboundedWindow(),
    val fonts: () -> ConsumerFonts = { ConsumerFonts() },
    val applyContext: () -> Unit = {},
)

/** A live screen whose scene and snapshot writes run on this test's scheduler. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun TestScope.testLiveScreen(
    setup: SceneSetup = liveSetup(),
    options: LiveScreenTestOptions = LiveScreenTestOptions(),
    scaledTextScene: () -> ScaledTextScene = liveScaledTextScene(),
    content: @Composable () -> Unit,
): LiveScreen = LiveScreen(
    content = content,
    setup = setup,
    textLayout = testServerTextLayout(),
    scaledTextScene = scaledTextScene,
    catalogVersion = SESSION_CATALOG,
    fonts = options.fonts,
    dispatcher = StandardTestDispatcher(scheduler = testScheduler),
    notifier = SnapshotNotifier(dispatcher = StandardTestDispatcher(scheduler = testScheduler)),
    frameTime = options.frameTime,
    measuringObserver = options.measuringObserver,
    measuringRounds = options.measuringRounds,
    clock = options.clock ?: testScheduler.timeSource,
    window = options.window,
    applyContext = options.applyContext,
)
