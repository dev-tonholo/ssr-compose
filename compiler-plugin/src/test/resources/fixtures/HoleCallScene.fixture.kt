package app.caller

import androidx.compose.runtime.Composable
import app.fixture.fixtureScene
import dev.tonholo.ssrcompose.core.data.DataValue
import dev.tonholo.ssrcompose.producer.internal.hole.HoleCall
import dev.tonholo.ssrcompose.producer.internal.hole.holeCalls
import dev.tonholo.ssrcompose.producer.internal.scene.ScreenScene

internal fun openScene(content: @Composable () -> Unit): ScreenScene =
    fixtureScene().apply { setContent(content = content) }

internal fun <T> composeOnce(content: @Composable () -> Unit, observe: (List<HoleCall>) -> T): T =
    openScene(content = content).use { scene ->
        scene.render()
        scene.read { roots -> observe(holeCalls(roots = roots)) }
    }

internal fun composedValues(content: @Composable () -> Unit): List<Pair<String, DataValue>> =
    composeOnce(content = content, observe = { calls -> calls.single().values.toList() })
