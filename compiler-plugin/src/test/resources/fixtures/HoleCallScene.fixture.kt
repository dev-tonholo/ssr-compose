package app.caller

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import app.fixture.FixtureTextEngine
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.core.handshake.FontScaleCurve
import dev.tonholo.ssrcompose.core.handshake.FontScalePoint
import dev.tonholo.ssrcompose.producer.internal.hole.HoleCall
import dev.tonholo.ssrcompose.producer.internal.hole.holeCalls
import dev.tonholo.ssrcompose.producer.internal.scene.SceneSetup
import dev.tonholo.ssrcompose.producer.internal.scene.ScreenScene
import dev.tonholo.ssrcompose.producer.internal.text.EngineFonts
import dev.tonholo.ssrcompose.producer.internal.text.ScaledTextScene
import dev.tonholo.ssrcompose.producer.internal.text.ServerTextLayout
import kotlinx.coroutines.Dispatchers

private const val SCENE_WIDTH_PX = 400
private const val SCENE_HEIGHT_PX = 800
private const val DEFAULT_DENSITY = 1f
private const val DEFAULT_FONT_SCALE = 1f

internal fun openScene(content: @Composable () -> Unit): ScreenScene = ScreenScene(
    setup = SceneSetup(
        widthPx = SCENE_WIDTH_PX,
        heightPx = SCENE_HEIGHT_PX,
        density = Density(density = DEFAULT_DENSITY, fontScale = DEFAULT_FONT_SCALE),
        layoutDirection = LayoutDirection.Ltr,
    ),
    coroutineContext = Dispatchers.Unconfined,
    textLayout = ServerTextLayout(engine = FixtureTextEngine, fonts = EngineFonts.empty()),
    readScaledTextScene = {
        ScaledTextScene(
            curve = FontScaleCurve(
                points = FontScaleCurve.SAMPLED_SIZES.map { sp ->
                    FontScalePoint(sp = sp, dp = sp * DEFAULT_FONT_SCALE)
                },
            ),
            fontScale = DEFAULT_FONT_SCALE,
        )
    },
).apply { setContent(content = content) }

internal fun <T> composeOnce(content: @Composable () -> Unit, observe: (List<HoleCall>) -> T): T =
    openScene(content = content).use { scene ->
        scene.render()
        scene.read { roots -> observe(holeCalls(roots = roots)) }
    }

internal fun composedValues(content: @Composable () -> Unit): List<Pair<String, DataValue>> =
    composeOnce(content = content, observe = { calls -> calls.single().values.toList() })
