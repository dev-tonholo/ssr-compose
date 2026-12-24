package dev.tonholo.ssrcompose.producer.probe

import dev.tonholo.ssrcompose.producer.internal.scene.sceneDispatcher
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.skiko.MainUIDispatcher

private const val GATE_TIMEOUT_NANOS = 100_000_000L

/** Where Compose's delayed callbacks go: `edt` (what Compose does), `scene` or `never`. */
@OptIn(DelicateCoroutinesApi::class)
internal object IndexProbe {
    @Volatile
    var mode: String = System.getenv("PROBE_MODE") ?: "edt"

    val counts = ConcurrentHashMap<String, AtomicInteger>()
    val stacks = ConcurrentHashMap<String, String>()
    val started = AtomicInteger()

    @Volatile
    var manager: Any? = null

    val samples = java.util.concurrent.ConcurrentLinkedQueue<String>()

    private fun read(target: Any, name: String): Any? =
        target.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(target)

    fun state(): String {
        val current = manager ?: return "unknown"
        val rects = read(target = current, name = "rects") ?: return "unknown"
        return "fragmented=${read(current, "isFragmented")} dirty=${read(current, "isDirty")} " +
            "size=${read(rects, "itemsSize")}"
    }

    /** Holds the caller until a delayed callback starts, or 100 ms pass. */
    fun awaitCallback() {
        opened.incrementAndGet()
        val before = started.get()
        val deadline = System.nanoTime() + GATE_TIMEOUT_NANOS
        while (started.get() == before && System.nanoTime() < deadline) Thread.onSpinWait()
    }

    val opened = AtomicInteger()

    private val synced = System.getenv("PROBE_SYNC") != null

    /** With PROBE_SYNC, holds a callback that is already running until the scene thread reaches the gate. */
    private fun awaitGate() {
        if (!synced) return
        val before = opened.get()
        val deadline = System.nanoTime() + GATE_TIMEOUT_NANOS
        while (opened.get() == before && System.nanoTime() < deadline) Thread.onSpinWait()
    }

    private val records = System.getenv("PROBE_RECORD") != null

    fun postDelayed(delayMillis: Long, block: () -> Unit): Any {
        if (records) note(event = "posted")
        if (mode == "never") return Unit
        val target = if (mode == "scene") sceneDispatcher else MainUIDispatcher
        return GlobalScope.launch(context = target) {
            delay(timeMillis = delayMillis)
            if (records) note(event = "ran")
            awaitGate()
            val before = state()
            val from = System.nanoTime()
            started.incrementAndGet()
            block()
            if (samples.size < 40) samples.add("$before -> ${state()} in ${(System.nanoTime() - from) / 1000} us")
        }
    }

    fun removePost(token: Any?) {
        (token as? Job)?.cancel()
    }

    private fun note(event: String) {
        val key = "$event on ${Thread.currentThread().name.substringBefore(delimiter = " @")}"
        counts.computeIfAbsent(key) { AtomicInteger() }.incrementAndGet()
        val frames = Throwable().stackTrace.drop(n = 2)
        val site = frames.filter { it.className.startsWith("androidx.compose.ui") }
            .drop(n = 1).take(n = 3).joinToString { "${it.fileName}:${it.lineNumber}" }
        if (stacks.size < 40) {
            stacks.putIfAbsent("$key via $site", frames.take(n = 30).joinToString(separator = "\n") { "    at $it" })
        }
    }
}
