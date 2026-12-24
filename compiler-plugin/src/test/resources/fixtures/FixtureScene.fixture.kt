package app.fixture

import dev.tonholo.ssrcompose.core.document.Viewport
import dev.tonholo.ssrcompose.core.handshake.DeviceContext
import dev.tonholo.ssrcompose.core.handshake.FontScaleCurve
import dev.tonholo.ssrcompose.core.handshake.FontScalePoint
import dev.tonholo.ssrcompose.core.handshake.LayoutDirection
import dev.tonholo.ssrcompose.core.handshake.Theme
import dev.tonholo.ssrcompose.producer.internal.scene.ScreenScene
import dev.tonholo.ssrcompose.producer.internal.scene.sceneSetup
import dev.tonholo.ssrcompose.producer.internal.text.EngineFonts
import dev.tonholo.ssrcompose.producer.internal.text.ScaledTextScene
import dev.tonholo.ssrcompose.producer.internal.text.ServerTextLayout
import kotlinx.coroutines.Dispatchers

private val fixtureDevice = DeviceContext(
    density = 1f,
    screenWidthPx = 400,
    screenHeightPx = 800,
    theme = Theme.Light,
    language = "en",
    fontScale = 1f,
    fontScaleCurve = FontScaleCurve(
        points = FontScaleCurve.SAMPLED_SIZES.map { sp -> FontScalePoint(sp = sp, dp = sp) },
    ),
    layoutDirection = LayoutDirection.Ltr,
)

internal fun fixtureScene(): ScreenScene = ScreenScene(
    setup = sceneSetup(viewport = Viewport(width = 400f, height = 800f), device = fixtureDevice),
    coroutineContext = Dispatchers.Unconfined,
    textLayout = ServerTextLayout(engine = FixtureTextEngine, fonts = EngineFonts.empty()),
    readScaledTextScene = {
        ScaledTextScene(curve = fixtureDevice.fontScaleCurve, fontScale = fixtureDevice.fontScale)
    },
)
