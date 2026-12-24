package dev.tonholo.ssrcompose.producer.probe

import dev.tonholo.ssrcompose.producer.internal.compat.SkikoSceneHostTest
import dev.tonholo.ssrcompose.producer.internal.scene.sceneDispatcher
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlinx.coroutines.runBlocking

/** Probe only: runs the test that failed, again and again, in one JVM. */
internal class ReproProbeTest {
    @Test
    fun `given the failed test, when repeated, then count its failures`() {
        // Arrange
        val outcomes = Outcomes()
        if (outcomes.seconds == 0L) return
        val workers = System.getenv("PROBE_THREADS")?.toInt() ?: 4
        val onScene = System.getenv("PROBE_ON_SCENE") != null
        fun once() {
            val suite = SkikoSceneHostTest()
            try {
                suite.`given a slot that layout replaces while measuring, when replaced often, then old ones are let go`()
            } catch (error: Throwable) {
                outcomes.record(error = error)
            } finally {
                runCatching { suite.closeOpenHosts() }.onFailure { outcomes.record(error = it) }
            }
            outcomes.runs.incrementAndGet()
        }

        // Act
        (1..workers).map {
            thread {
                while (outcomes.isRunning()) {
                    if (onScene) runBlocking(context = sceneDispatcher) { once() } else once()
                }
            }
        }.forEach { it.join() }

        // Assert
        outcomes.write(header = "failed-test workers=$workers onScene=$onScene")
    }
}
