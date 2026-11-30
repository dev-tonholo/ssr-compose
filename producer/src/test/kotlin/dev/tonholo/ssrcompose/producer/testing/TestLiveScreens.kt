package dev.tonholo.ssrcompose.producer.testing

import androidx.compose.runtime.Composable
import dev.tonholo.ssrcompose.producer.internal.LiveScreen
import dev.tonholo.ssrcompose.producer.internal.SnapshotNotifier
import dev.tonholo.ssrcompose.producer.internal.measuring.MeasuringObserver
import dev.tonholo.ssrcompose.producer.internal.scene.FrameTimeSource
import dev.tonholo.ssrcompose.producer.internal.scene.SceneSetup
import dev.tonholo.ssrcompose.producer.internal.text.ScaledTextScene
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope

/** A live screen whose scene and snapshot writes run on this test's scheduler. */
internal fun TestScope.testLiveScreen(
    setup: SceneSetup = liveSetup(),
    frameTime: FrameTimeSource = FrameTimeSource.Monotonic,
    measuringObserver: MeasuringObserver = FakeMeasuringObserver(),
    scaledTextScene: () -> ScaledTextScene = liveScaledTextScene(),
    content: @Composable () -> Unit,
): LiveScreen = LiveScreen(
    content = content,
    setup = setup,
    scaledTextScene = scaledTextScene,
    dispatcher = StandardTestDispatcher(scheduler = testScheduler),
    notifier = SnapshotNotifier(dispatcher = StandardTestDispatcher(scheduler = testScheduler)),
    frameTime = frameTime,
    measuringObserver = measuringObserver,
)
