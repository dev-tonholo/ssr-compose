package dev.tonholo.ssrcompose.producer.internal.session

import androidx.compose.runtime.CompositionLocalProvider
import dev.tonholo.ssrcompose.core.document.Viewport
import dev.tonholo.ssrcompose.core.message.ConsumerMessage
import dev.tonholo.ssrcompose.producer.Consumer
import dev.tonholo.ssrcompose.producer.LocalConsumer
import dev.tonholo.ssrcompose.producer.internal.LiveScreen
import dev.tonholo.ssrcompose.producer.internal.ProducerEnvironment
import dev.tonholo.ssrcompose.producer.internal.Revisions
import dev.tonholo.ssrcompose.producer.internal.registry.ScreenRegistry
import dev.tonholo.ssrcompose.producer.internal.scene.SceneTaskWatch
import dev.tonholo.ssrcompose.producer.internal.scene.sceneDispatcher
import dev.tonholo.ssrcompose.producer.internal.scene.sceneSetup
import dev.tonholo.ssrcompose.producer.internal.text.ScaledTextScene
import java.util.Locale
import kotlinx.coroutines.CoroutineScope

/** Looks up and opens screens for one session with shared revisions. */
internal class ScreenOpening(
    private val screens: ScreenRegistry,
    private val consumer: Consumer,
    private val environment: ProducerEnvironment,
    private val measuring: ScreenMeasuring,
    private val wantedFonts: WantedFonts,
    private val deviceChanges: DeviceChanges,
    private val taskWatch: SceneTaskWatch,
) {
    private val revisions = Revisions()

    /** Opens [request] for this session's catalog, or returns null when the name is absent. */
    fun open(scope: CoroutineScope, request: ConsumerMessage.OpenScreen): OpenedScreen? {
        wantedFonts.apply()
        val content = screens.screen(catalogVersion = consumer.catalogVersion, name = request.screen) ?: return null
        val setupFor = { viewport: Viewport -> sceneSetup(viewport = viewport, device = deviceChanges.latest) }
        val live = LiveScreen(
            content = { CompositionLocalProvider(LocalConsumer provides consumer, content = content) },
            setup = setupFor(request.viewport),
            textLayout = environment.textLayout,
            scaledTextScene = {
                val device = consumer.device
                ScaledTextScene(
                    curve = device.fontScaleCurve,
                    fontScale = device.fontScale,
                    locale = Locale.forLanguageTag(device.language),
                )
            },
            catalogVersion = consumer.catalogVersion,
            fonts = { consumer.fonts },
            dispatcher = environment.sceneContext ?: sceneDispatcher,
            revisions = revisions,
            measuringObserver = measuring.observer(screen = request.screen),
            measuringRounds = measuring.extraRounds,
            clock = environment.measuringClock,
            applyContext = wantedFonts::apply,
            applyDevice = { device -> consumer.device = device },
            taskMarks = taskWatch.marksTasksOf(screen = request.screen),
        )
        return OpenedScreen(name = request.screen, screen = live, setupFor = setupFor, scope = scope)
    }
}
