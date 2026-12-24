package dev.tonholo.ssrcompose.producer.probe

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.tonholo.ssrcompose.producer.internal.compat.SkikoSceneHost
import dev.tonholo.ssrcompose.producer.internal.scene.SceneSetup
import dev.tonholo.ssrcompose.producer.internal.scene.sceneDispatcher
import dev.tonholo.ssrcompose.producer.internal.scene.withSceneLock
import java.util.concurrent.locks.LockSupport
import kotlin.random.Random
import kotlin.test.Test
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield

/** Probe only: opens a few scenes on the scene thread, replaces a slot in each, and closes them. */
internal class ChurnProbeTest {
    @Test
    fun `given scenes that replace a slot, when churned, then count the failures`() {
        // Arrange
        val outcomes = Outcomes()
        if (outcomes.seconds == 0L) return
        val rows = System.getenv("PROBE_ROWS")?.toInt() ?: 200
        val scenes = System.getenv("PROBE_SCENES")?.toInt() ?: 4
        val sleep = System.getenv("PROBE_SLEEP")?.toLong() ?: 0L
        val jitter = (System.getenv("PROBE_JITTER_US")?.toLong() ?: 2000L) * 1_000
        val gate = System.getenv("PROBE_GATE")
        val gateRow = System.getenv("PROBE_GATE_ROW")?.toInt() ?: (rows - 1)
        val statics = System.getenv("PROBE_STATIC")?.toInt() ?: 0
        val keyed = System.getenv("PROBE_CONTENT") == "keyed"
        val two = System.getenv("PROBE_CONTENT") == "two"
        val setup = SceneSetup(
            widthPx = 400,
            heightPx = 1000,
            density = Density(density = 2f),
            layoutDirection = LayoutDirection.Ltr,
        )

        val gateOnPlace = Modifier.layout { measurable, limits ->
            val placeable = measurable.measure(limits)
            layout(placeable.width, placeable.height) {
                IndexProbe.awaitCallback()
                placeable.place(0, 0)
            }
        }

        // Act
        while (outcomes.isRunning()) {
            runBlocking(context = sceneDispatcher) {
                var generation by mutableIntStateOf(value = 0)
                val hosts = List(size = scenes) {
                    withSceneLock {
                        SkikoSceneHost(setup = setup, coroutineContext = Dispatchers.Unconfined, onInvalidated = {})
                    }
                }
                try {
                    hosts.forEach { host ->
                        withSceneLock {
                            host.setContent {
                                repeat(statics) { Box(modifier = Modifier.size(size = 1.dp)) }
                                if (keyed) {
                                    key(generation) {
                                        repeat(rows) { row ->
                                            val modifier = when {
                                                gate == "detach" && row == gateRow -> GateOnDetach
                                                gate == "place" && row == 0 && !two -> gateOnPlace
                                                else -> Modifier
                                            }
                                            Box(modifier = modifier.size(size = 10.dp)) { BasicText(text = "$row") }
                                        }
                                    }
                                } else {
                                repeat(if (two) 2 else 1) { column ->
                                SubcomposeLayout { constraints ->
                                    val current = generation
                                    val placeables = subcompose(slotId = current) {
                                        repeat(rows) { row ->
                                            val modifier = when {
                                                gate == "detach" && row == gateRow -> GateOnDetach
                                                gate == "place" && row == 0 && (!two || column == 1) -> gateOnPlace
                                                else -> Modifier
                                            }
                                            Box(modifier = modifier.size(size = 10.dp)) { BasicText(text = "$row") }
                                        }
                                    }.map { it.measure(constraints) }
                                    if (sleep > 0) {
                                        LockSupport.parkNanos(sleep * 1_000_000 + Random.nextLong(-jitter, jitter))
                                    }
                                    layout(width = constraints.maxWidth, height = constraints.maxHeight) {
                                        placeables.forEach { it.place(x = 0, y = 0) }
                                    }
                                }
                                }
                                }
                            }
                        }
                    }
                    IndexProbe.manager = rectManagerOf(host = hosts.last())
                    repeat(times = 20) { step ->
                        Snapshot.withMutableSnapshot { generation = step + 1 }
                        hosts.forEach { host -> withSceneLock { host.renderFrame(nanoTime = step * 16_000_000L) } }
                        yield()
                    }
                } catch (error: Throwable) {
                    outcomes.record(error = error)
                } finally {
                    hosts.forEach { host ->
                        runCatching { withSceneLock { host.close() } }.onFailure { outcomes.record(error = it) }
                    }
                }
                outcomes.runs.incrementAndGet()
            }
        }

        // Assert
        outcomes.write(header = "churn rows=$rows scenes=$scenes sleep=$sleep gate=$gate gateRow=$gateRow statics=$statics keyed=$keyed two=$two")
    }

    private fun rectManagerOf(host: SkikoSceneHost): Any {
        val root = withSceneLock { host.semanticsRoots() }.first()
        fun call(target: Any, prefix: String): Any {
            val method = target.javaClass.methods.first { it.name.startsWith(prefix) && it.parameterCount == 0 }
            method.isAccessible = true
            return checkNotNull(method.invoke(target))
        }
        return call(call(call(root, "getLayoutNode"), "getOwner"), "getRectManager")
    }
}
