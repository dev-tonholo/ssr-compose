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

private const val SCREEN_WIDTH_PX = 400
private const val SCREEN_HEIGHT_PX = 800
private const val SCREEN_DENSITY = 1f
private const val SCREEN_FONT_SCALE = 1f
private const val SCREEN_LANGUAGE = "en"

private val fixtureDevice = DeviceContext(
    density = SCREEN_DENSITY,
    screenWidthPx = SCREEN_WIDTH_PX,
    screenHeightPx = SCREEN_HEIGHT_PX,
    theme = Theme.Light,
    language = SCREEN_LANGUAGE,
    fontScale = SCREEN_FONT_SCALE,
    fontScaleCurve = FontScaleCurve(
        points = FontScaleCurve.SAMPLED_SIZES.map { sp -> FontScalePoint(sp = sp, dp = sp) },
    ),
    layoutDirection = LayoutDirection.Ltr,
)

internal fun fixtureScene(): ScreenScene = ScreenScene(
    setup = sceneSetup(
        viewport = Viewport(width = SCREEN_WIDTH_PX.toFloat(), height = SCREEN_HEIGHT_PX.toFloat()),
        device = fixtureDevice,
    ),
    coroutineContext = Dispatchers.Unconfined,
    textLayout = ServerTextLayout(engine = FixtureTextEngine, fonts = EngineFonts.empty()),
    readScaledTextScene = {
        ScaledTextScene(curve = fixtureDevice.fontScaleCurve, fontScale = fixtureDevice.fontScale)
    },
)
