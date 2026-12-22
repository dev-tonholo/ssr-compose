package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.producer.Producer
import kotlin.time.Duration

internal const val STAGE = 3
internal const val SESSIONS = 20
private const val STAGE_READINGS = 20
private const val ROOMY_HEAP_KB = Long.MAX_VALUE / 100
private const val BASE_LINE = "LOAD base:"

/** Builds runs of the load test on a machine and memory that answer as told, and keeps the lines they print. */
internal class LoadRunFixture {
    val lines = mutableListOf<String>()
    val settings = LoadSettings(sessions = SESSIONS, stage = STAGE, screen = LoadScreen.Empty, hold = Duration.ZERO)

    private var isWarmedUp = false

    /** The host answers [hasRoomInWarmUp] until the base reading, and [mayOpenAfter] from then on. */
    fun run(
        load: LoadProducer = LoadProducer(),
        producer: Producer = load.producer,
        mayOpenAfter: (Int) -> Boolean = { true },
        hasRoomInWarmUp: (Int) -> Boolean = { true },
        settings: LoadSettings = this.settings,
        onLine: (String) -> Unit = {},
        swappedKb: () -> Long? = { 0 },
        heapMaxKb: Long = ROOMY_HEAP_KB,
        loadAverage: Double = 0.0,
    ): LoadRun = LoadRun(
        settings = settings,
        producer = producer,
        countUp = load::countUp,
        stages = stagesReading(
            memory(heapUsedKb = 50_000),
            memory(heapUsedKb = 60_000),
            *Array(size = STAGE_READINGS) { memory(heapUsedKb = 63_000) },
        ),
        host = Host(
            mayOpenAfter = { held -> if (isWarmedUp) mayOpenAfter(held) else hasRoomInWarmUp(held) },
            availableKb = { null },
            swappedKb = swappedKb,
            residentKb = { 0 },
            heapMaxKb = heapMaxKb,
            loadAverage = { loadAverage },
        ),
        report = LoadReport(
            print = { line ->
                lines.add(element = line)
                if (line.startsWith(BASE_LINE)) isWarmedUp = true
                onLine(line)
            },
        ),
    )
}
