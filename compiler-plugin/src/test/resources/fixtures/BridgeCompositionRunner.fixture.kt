@file:JvmName("BridgeCompositionRunner")

package app.caller

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import app.bridge.v1.Greeting as FirstGreeting
import app.bridge.v2.Greeting as SecondGreeting
import app.bridge.v4.Banner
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

private fun openScene(content: @Composable () -> Unit): ScreenScene = ScreenScene(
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

private fun <T> composeOnce(content: @Composable () -> Unit, observe: (List<HoleCall>) -> T): T =
    openScene(content = content).use { scene ->
        scene.render()
        scene.read { roots -> observe(holeCalls(roots = roots)) }
    }

private fun describedAfter(content: @Composable () -> Unit): String =
    composeOnce(content = content, observe = { calls -> calls.describe() })

private fun List<HoleCall>.describe(): String =
    joinToString(separator = ", ", prefix = "[", postfix = "]") { it.describe() }

private fun HoleCall.describe(): String {
    val slotDescriptions = slots.entries.map { [slotName, children] -> "slot $slotName${children.describe()}" }
    val inner = slotDescriptions.joinToString(separator = ", ", prefix = "[", postfix = "]")
    return "$name@${catalogVersion.value}${values.mapValues { [_, value] -> value.describe() }}$inner"
}

private fun DataValue.describe(): String = (this as? DataValue.Text)?.value ?: toString()

fun everyParameter(): String = describedAfter {
    FirstGreeting(title = "Welcome", onSelect = {}, subtitle = "Details") {
        FirstGreeting(title = "Nested", onSelect = {})
    }
}

fun twoBridges(): String = describedAfter {
    FirstGreeting(title = "Welcome", onSelect = {})
    SecondGreeting(title = "Welcome", onSelect = {}, badge = "New")
}

fun optionalLeftOut(): String = describedAfter {
    FirstGreeting(title = "Welcome", onSelect = {})
}

fun defaultedTitleLeftOut(): String = describedAfter {
    Banner()
}

fun defaultedTitleGiven(): String = describedAfter {
    Banner(title = "Hello")
}

fun actionArgument(): String {
    var received = ""
    composeOnce(
        content = { FirstGreeting(title = "Welcome", onSelect = { selected -> received = selected }) },
        observe = { calls ->
            val greeting = calls.single()
            greeting.actions.getValue(key = "onSelect").invoke(argument = "clicked")
        },
    )
    return received
}

fun recomposedNode(): String {
    val title = mutableStateOf(value = "Welcome")
    return openScene(content = { FirstGreeting(title = title.value, onSelect = {}) }).use { scene ->
        scene.render()
        title.value = "Updated"
        Snapshot.sendApplyNotifications()
        scene.render()
        scene.read { roots -> holeCalls(roots = roots).describe() }
    }
}
