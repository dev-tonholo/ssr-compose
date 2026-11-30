package dev.tonholo.ssrcompose.producer.testing

import androidx.compose.runtime.Composable
import dev.tonholo.ssrcompose.producer.internal.LiveScreen
import dev.tonholo.ssrcompose.producer.internal.SnapshotNotifier
import dev.tonholo.ssrcompose.producer.internal.measuring.MeasuringObserver
import dev.tonholo.ssrcompose.producer.internal.scene.FrameTimeSource
import dev.tonholo.ssrcompose.producer.internal.scene.SceneSetup
import dev.tonholo.ssrcompose.producer.internal.text.ScaledTextScene
import kotlin.time.TimeSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope

private const val DEFAULT_MEASURING_ROUNDS = 4

/** Test-only configuration for [testLiveScreen]. */
internal data class LiveScreenTestOptions(
    val frameTime: FrameTimeSource = FrameTimeSource.Monotonic,
    val measuringObserver: MeasuringObserver = FakeMeasuringObserver(),
    val measuringRounds: Int = DEFAULT_MEASURING_ROUNDS,
    val clock: TimeSource? = null,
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
    scaledTextScene = scaledTextScene,
    catalogVersion = SESSION_CATALOG,
    dispatcher = StandardTestDispatcher(scheduler = testScheduler),
    notifier = SnapshotNotifier(dispatcher = StandardTestDispatcher(scheduler = testScheduler)),
    frameTime = options.frameTime,
    measuringObserver = options.measuringObserver,
    measuringRounds = options.measuringRounds,
    clock = options.clock ?: testScheduler.timeSource,
)
