package dev.tonholo.ssrcompose.producer.probe

import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/** Probe only: counts the runs of a workload and the exceptions it and other threads throw. */
internal class Outcomes {
    val seconds = System.getenv("PROBE_SECONDS")?.toLong() ?: 0L
    val runs = AtomicInteger()
    private val failures = ConcurrentHashMap<String, AtomicInteger>()
    private val traces = ConcurrentHashMap<String, String>()
    private val deadline = System.nanoTime() + seconds * 1_000_000_000

    init {
        Thread.setDefaultUncaughtExceptionHandler { _, error -> record(error = error) }
        repeat(System.getenv("PROBE_BURN")?.toInt() ?: 0) {
            thread(isDaemon = true) { while (System.nanoTime() < deadline) Unit }
        }
    }

    fun isRunning(): Boolean = System.nanoTime() < deadline

    fun record(error: Throwable) {
        val frame = error.stackTrace.firstOrNull { it.className.startsWith("androidx") }
        val thread = Thread.currentThread().name.substringBefore(delimiter = " @")
        val message = error.message?.replace(Regex(pattern = "\\d+"), "N")
        val key = "${error.javaClass.simpleName} on $thread: $message at $frame"
        failures.computeIfAbsent(key) { AtomicInteger() }.incrementAndGet()
        traces.putIfAbsent(key, error.stackTraceToString())
    }

    fun write(header: String) {
        val report = buildString {
            appendLine("$header mode=${IndexProbe.mode} seconds=$seconds runs=${runs.get()}")
            appendLine("failures=${failures.values.sumOf { it.get() }}")
            failures.forEach { (key, count) -> appendLine("${count.get()} x $key") }
            IndexProbe.counts.forEach { (key, count) -> appendLine("${count.get()} x $key") }
            IndexProbe.samples.forEach(::appendLine)
            traces.values.forEach { appendLine(it) }
            IndexProbe.stacks.forEach { (key, stack) -> appendLine("$key\n$stack") }
        }
        File(System.getenv("PROBE_OUT")).writeText(text = report)
    }
}
