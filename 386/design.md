# Design C: the load test (T129, #386)

Mode: design. Read at `main` `411afd4e`. Nothing was built or run for this design. Every number has its source, and what only a run can settle is in "Unproven".

R means `specs/001-consumer-catalog-bridge/research.md`.

## Summary

- A new `loadTest` source set in `producer` serves real sessions through the public `Producer.serve(connection)`. Each app is faked by one object that is itself the `Connection`: it answers inside `send`, so it needs no coroutine and no thread.
- One program, `SessionLoad.kt`, opens sessions in stages, reads memory after each stage, and prints each line at once. A run that stops at 8,000 sessions has already printed its figure per session.
- The small run goes through Gradle. The full run starts the same program with plain `java`, because the Gradle and Kotlin daemons would take memory the sessions need.
- Slice 1 gives the memory figure. Before any code, the existing `scaleTest` can give a first one for merged code.
- With the last figures measured on the laptop, 10,000 sessions need about 29 GiB of the 27 to 30 GiB available. That is too close to run without swapping, so the run keeps 3 GiB free and will probably stop between about 8,200 and 9,300. The new text engine may have changed the cost of a session, and nobody has measured that.

## The memory arithmetic

The last laptop figures are 1,105 KB of heap and 1,673 KB of native memory per session at 3,000 sessions (P47, R:4436). They come from a prototype whose text was measured by Skia. Merged code measures text with layoutlib, so both numbers may have moved.

| Part, at 10,000 sessions | GiB |
|---|---|
| Live heap, 10,000 x 1,105 KB | 10.5 |
| Heap size needed, so that live data fills 85% of it | 12.4 |
| Native memory, 10,000 x 1,673 KB | 16.0 |
| Process base outside the heap: 0.3 in P47, plus at most 0.4 for layoutlib (R:2699) | 0.7 |
| Total: heap size, native memory and base | 29.1 |

The brief gives about 27 GiB free, and P47 started with 29.9. The run keeps 2.9 GiB (3,000 MB) free (section 6), and 1,000 sessions take 2.84 GiB with their share of the heap. So `(available - 2.9 - 0.7) / 2.84` thousand sessions fit: about 8,200 with 27 GiB and 9,300 with 29.9.

At 29.9 GiB, 10,000 sessions would leave under 1 GiB free. So a stop at 9,300 is our reserve speaking, and the report must say that beside the projected total.

The owner's budget of 2,867 KB per session counts memory in use after a collection, with no headroom for the collector (R:3110). A session can meet that budget and 10,000 can still not fit. The report therefore prints two totals: memory in use after a collection, and memory the process holds.

## 1. Boundaries

| Part | Owns | Must not know |
|---|---|---|
| `producer/src/loadTest` | The fake app, the screens, the phases, the report, and the harness's own tests | `producer.internal`, except the constant `SCENE_THREAD_NAME`, which it needs to find the thread |
| `producer/src/test/.../memory` | `ProcessMemory`, `HostGuard`, `ScreenCost`, `FiftyRows`. The load test uses them and copies none | The load test |
| `producer/src/main` | Nothing changes | |

The harness enters at `Producer { }` and `Producer.serve(connection)`. So it covers admission, the session's coroutines and channels, the scene, the reader and the codec. `LiveScreenMemoryScaleTest` covers only the scene and the reader.

`loadTest` sees `test` through `associateWith`. The Kotlin Gradle plugin 2.4.21 then adds the outputs of `test` and `main` and all their declared dependencies, `runtimeOnly` ones included (`KotlinCompilationAssociator.kt`, read, not run). That is how it gets Skiko and layoutlib with no new dependency line. `gradle-plugin/build.gradle.kts:29-33` uses the same call for `functionalTest`.

## 2. Interfaces

No public API, message or file format changes. All of the following is `internal`, in package `dev.tonholo.ssrcompose.producer.load`.

### Gradle, in `producer/build.gradle.kts`

| Task | What it does | In `check` |
|---|---|---|
| `loadTest` (`JavaExec`) | Runs the program. `-PloadHeap=2g` (default) sets `-Xms` and `-Xmx`; `-PloadArgs="sessions=300 stage=100"` is split on spaces | No |
| `loadTestArgs` | Writes `producer/build/load-test/java.args`: the flags, the class path and the main class, with no heap size | No |
| `loadHarnessTest` (`Test`) | Runs the harness's own JUnit tests from the `loadTest` source set | Yes |

`loadHarnessTest` is in `check` so that `build` compiles the harness and it cannot rot. Its longest test opens 20 sessions.

Flags for both ways of running: `-XX:+UseG1GC -XX:+AlwaysPreTouch -XX:NativeMemoryTracking=summary -XX:+ExitOnOutOfMemoryError -Djava.awt.headless=true --enable-native-access=ALL-UNNAMED`, and `ssrcompose.layoutlib.home` set to the folder the tests use. `skiko.collect.stat` stays off, because it adds work to each native allocation while the run times things. The allocator stays at its defaults, as R:3110 decided.

### The program

```kotlin
internal data class LoadSettings(
    val sessions: Int = 300,
    val stage: Int = 100,
    val rate: Int? = null,
    val screen: LoadScreen = LoadScreen.Rows,
    val guard: HostGuard,
) {
    companion object { fun parse(arguments: List<String>): LoadSettings }
}

internal enum class LoadScreen(val label: String) { Rows("rows"), Empty("empty") }

/** One fake app. It answers the producer inside [send]. */
internal class LoadClient(
    val number: Int,
    private val screen: LoadScreen,
    private val listener: ClientListener,
) : Connection {
    fun introduce()
    fun open(screen: LoadScreen)
}

internal interface ClientListener {
    fun onScreen(client: LoadClient, shown: ShownScreen)
    fun onProblem(client: LoadClient, problem: String)
}

internal class HeldSessions(
    private val producer: Producer,
    private val scope: CoroutineScope,
) {
    val count: Int
    suspend fun openOneByOne(count: Int, screen: LoadScreen, mayOpenAfter: (Int) -> Boolean): Int
    suspend fun close(count: Int)
}
```

Arguments are `key=value`: `sessions`, `stage`, `rate`, `screen`, `floor`, `margin`, `resident`. An unknown key is refused. `floor`, `margin` and `resident` fill `HostGuard` and default to the values in `MemoryReport.kt:6-8`, which are safe on a shared machine. With no `rate`, sessions open one after another.

Exit status: 0 when every check passed, 1 when a check failed, 3 when `HostGuard` ended the process.

### The seam for T103

T103 adds to this source set. A client's `Introduction` is built in one place, `LoadIntroduction.kt`, and the producer in one place, `LoadProducer.kt`. More catalog versions change those two files, and a new phase is one more function in the program. This design builds nothing else for T103.

## 3. The fake app

### What it does

1. When it arrives, it puts the encoded `Introduce` in its queue, and `producer.serve(client)` starts.
2. On `Accepted`, it queues `OpenScreen`.
3. On `Screen`, it takes the time first. Then it decodes the frame with `MessageCodec.json()`, checks it, and queues `ScreenApplied(revision, shown = true)`.
4. On `Refused`, `ScreenUnavailable`, a frame it cannot decode, a pending screen, or a `serve` that ends early, it reports a problem. One problem ends the run with status 1. Every `ProducerEvent` is a problem too.

A `Screen` that is never acknowledged stops that session (messages.md rule 14), so step 3 is what makes later phases measure anything. Every wait has a time limit and says how many sessions did not answer.

The fake app reports no component sizes until slice 5, because the 50-row screen has no app component.

### Which session is which

The client puts its number in `AppIdentity.flavor`. The screen reads it through `LocalConsumer.current.app.flavor` and writes it in every row, so all sessions have different texts, as in `MemoryScreen`. The client checks that the row texts it gets carry its own number. That is the "without mixing up any two apps" part of SC-011, checked on every frame of every session.

### Decoding

It decodes every frame in full with the real codec. Reading only the revision would need hand-written JSON parsing, which `.ai/rules/code-style.md` rule 13 forbids, or a serialization plugin on a published module.

### Keeping it out of the numbers

- Its memory is one object, one channel and one flow per session. The channel is unlimited but holds at most three small frames, because the client only answers. The estimate is under 2 KB per session, less than 0.1% of the figure. It keeps no document and no frame.
- Its processor time runs on `Dispatchers.Default`, never on the scene thread. The harness adds up the thread time spent in the client and reports it as a share of the process. Above 10%, the report marks that phase's times as disturbed by the client.
- The numbers that matter most come from the scene thread's own processor time, read with `ThreadMXBean`. No client work can be in it.
- A run with `screen=empty` measures a session with no content. It is the cost of the session, its coroutines, an empty scene and the fake app together. R:5112 lists that cost as not proven.

## 4. Data flow and phases

The screen is the 50-row screen of the earlier runs: 1080 x 2340 pixels, density 3, 100 texts in the bundled Roboto, called through `ScaledBasicText`. The text rewrite does not run on `producer`'s own code. One text of the first row also shows a counter that every session reads.

| Phase | What happens | What it prints | Slice |
|---|---|---|---|
| Environment | Nothing opens | Java version, flags, allocator variables, processors, frequency governor, load average, available memory, swap in use | 1 |
| Warm up | 20 sessions open and close, then the base is read | Base memory | 1 |
| Ramp | Sessions open in stages. After each stage, arrivals stop and memory is read | Memory line per stage. From slice 2: time to first screen at p50, p95, p99 and maximum per stage, and the largest number of sessions waiting | 1, 2 |
| Hold | 60 seconds with nothing to do | Frames sent (must be 0), scene thread and process processor time | 3 |
| New screens per second | 300 held sessions, or all when fewer are held, disconnect. When their scenes are closed, 300 new ones arrive at once | 300 divided by the time to the last first screen; scene thread time per new screen | 2 |
| Frames per second | 1, 2, 4, 8, 16 and 32 sessions switch to an animating screen, 10 seconds each | Frames per second in all, and for the slowest and fastest session; time to first screen of 5 new sessions during it | 4 |
| One state write | The shared counter goes up once. Three times | Time until the first, median, p95 and last session has the new value; sessions per second; scene thread time per session | 3 |

Every phase also prints wall time, scene thread time, process time, time in garbage collection, the client's share, and the load average at its end.

### How each time is taken

- Time to first screen starts when the session was due to arrive, not when the harness got to it. If the producer falls behind, the wait counts. It ends when the producer hands the first `Screen` to `Connection.send`.
- Arrivals are evenly spaced at the stated rate. The clock starts again at each stage, so a memory reading never counts as waiting time.
- A frame is one `Screen` received. The producer sends nothing when a document did not change (`FrameNumbering.frameToSend`), so the animating screen changes one text on each frame.
- The state write starts just before the write and ends for a session when its client gets the new value.

### The arrival rate

The full run states `rate` as about 60% of the "new screens per second" that a small run measured on the same quiet laptop. P47 opened 61 sessions a second one after another (3,000 in 48.8 s), before the layoutlib text engine. That engine may add 12 to 19 ms per new screen (R:2870, from Mac numbers), which would leave about 30 a second, so 20 a second is the likely rate. The 20 to 22 ms per new screen in the brief is from P17: a Mac under load, a drawn scene and Compose 1.12.2.

### When a step fails

| Failure | Result |
|---|---|
| Available memory reaches `floor + margin`, or the process has memory in swap | No more sessions open. The later phases run with those held, and the report says why it stopped |
| The next stage would fill the heap past 85% | The same, with "heap" as the reason |
| Available memory reaches `floor` | `HostGuard` ends the process with status 3. All lines so far are already printed |
| The heap runs out | The JVM ends, through `ExitOnOutOfMemoryError` |
| A client reports a problem or a wait runs out | The run prints it and ends with status 1 |

## 5. Memory: how it is read

- `ProcessMemory.settled()` collects garbage 10 times with pauses, so that Skiko's cleaner can free native objects, and then reads. It is used as it is.
- The heap is fixed and touched at the start, so resident memory that grows is native memory (`MemoryReport.kt:15-17`).
- The figure per session is the slope between the first and the last stage: `ScreenCost.between(base = first, live = last, screens = last - first)`. One-off costs of the first sessions stay out. P47 shows why: 4,069 KB at 300 sessions, 3,716 KB at 2,000, for the same code.
- Before each collection it also prints resident memory, which includes native garbage.
- Swap is read from `VmSwap` in `/proc/self/status`. A stage with a value above zero is printed as "swapped, not valid".
- On macOS there is no `/proc`. There only the resident limit protects the machine, so the full run is for Linux only.

At 10,000 sessions each reading makes 10 full collections of about 11 GB. That may take a minute or more. With stages of 1,000, there are 10 readings.

After each stage the program prints how many sessions the machine can hold and the heap to give the next run:

```text
heapMb      = (baseHeapKb + sessions * heapKb) / 0.85 / 1024
sessionsFit = (availableKb - reserveKb - baseNativeKb) / (heapKb / 0.85 + nativeKb)
```

`availableKb` is the machine's available memory at the base reading plus what the process itself held then, since the heap is already taken at that point. `baseNativeKb` is resident memory minus the heap at the base reading. `reserveKb` is `floor + margin`. `heapKb` and `nativeKb` are the slopes. The line says "projected, not measured".

## 6. Constraints and numbers

| Need | Number or check |
|---|---|
| Largest input | 10,000 sessions of 50 rows; one frame in flight each; 10,000 answers per state write |
| Memory of the harness | One `LongArray` of 80 KB per timed phase, and the clients of section 3 |
| Memory kept free in the full run | `floor=1500 margin=1500`. New sessions take about 165 MB a second at 61 a second, and the guard looks every 500 ms, so a stop is at most about 85 MB late. The rest of the margin is for native garbage during the later phases, which is not measured |
| Heap in the full run | `heapMb` from the small run, for the sessions that fit. A larger heap takes memory from native |
| Time for the full run | About 40 minutes by arithmetic: ramp 8 to 17, readings 10 to 20, three writes of 31 seconds or more, and the rest. Book 90 minutes |

The trade-off: one JVM for both sides is simple and lets the client take times with no clock difference. In return the client shares the garbage collector with the server. Section 3 measures that instead of assuming it is small.

## 7. Pass and fail

| Number | Against | Verdict |
|---|---|---|
| Sessions held at once | SC-011 | Checked. Met for one catalog version when all 10,000 are open, each got its own screen, none ended, no `ProducerEvent` came and nothing was swapped. The "10 served catalog versions" part stays open until T103 |
| Time to first screen, p99 per stage | SC-005, 1 second | Checked one way only, as below |
| Memory per session | 2,867 KB in use after a collection | Reported beside the budget |
| Frames sent while idle | 0 (ADR 0028) | Checked |
| New screens per second, frames per second, cost of a state write | No requirement gives a number | Reported |

SC-005 is measured on a device over a local network. The number here is only the server's share: admission, waiting for the scene thread, composition, layout, reading and encoding. It has no network, no decoding on the device and no drawing. So the report has two possible lines:

- p99 at 1 second or more: "SC-005 cannot hold at this rate".
- p99 under 1 second: "SC-005 not ruled out". It never says "met".

### What the state write will show

An update of one 50-row screen took 3.0 to 3.1 ms on the laptop, laid out only (P38). On one scene thread, a write that 10,000 screens read therefore takes about 31 seconds to reach the last one. A write read by about 32 screens takes 100 ms. This matters for T103, see "Owner decisions".

## 8. The small run

```sh
./gradlew :producer:loadTest -PloadArgs="sessions=300 stage=100"
```

It can tell:

- that the harness works from end to end, and that no session gets another's screen;
- the memory per session, roughly. It reads high, by about 10% between 300 and 2,000 sessions in P47;
- the heap size and the likely session count for the full run.

It cannot tell:

- anything about SC-011. A few hundred sessions must not be multiplied by 33 and called a result;
- any time or rate while other work runs. The report prints "machine not idle, times not valid" when the load average at the start is above 1;
- how garbage collection behaves with an 11 GB live heap, or what a state write costs with 10,000 readers.

A second run with `screen=empty` gives the cost of a session without its content.

## 9. The full run

Only with the owner's time slot, on the quiet laptop, on mains power, with the governor at `performance` as in P47.

```sh
./gradlew --no-daemon -Pkotlin.compiler.execution.strategy=in-process :producer:loadTestArgs
set -o pipefail
java -Xms<heap>m -Xmx<heap>m @producer/build/load-test/java.args \
  sessions=10000 stage=1000 rate=<rate> floor=1500 margin=1500 resident=40000 | tee load-report.txt
```

`java` must be version 21 or later, which the text engine needs (`TextEngineRuntime.kt`). The first line leaves no Gradle or Kotlin process behind. Do not use `./gradlew --stop`: it stops other people's builds (`.crew/lessons.md:74-78`). Daemons that are already there end by themselves after 15 idle minutes.

## 10. Invariants

| Invariant | What holds it |
|---|---|
| The load run never starts from `build` or `check` | `./gradlew check --dry-run` lists `loadHarnessTest` and not `loadTest` |
| The harness enters through the public API | `git grep -n "producer.internal" -- producer/src/loadTest` finds only the `SCENE_THREAD_NAME` import |
| Every `Screen` is acknowledged | Slice 1, test 2 |
| No session shows another's screen | Slice 1, test 3, and the check on every frame |
| Waiting time counts from the due time | Slice 2, test 1 |
| Every stage line is printed before the next stage starts | Slice 1, test 6 |
| The figure per session has no one-off costs in it | Slice 1, test 4 |

## 11. Risks and edge cases

- The run stops early. This is likely, and the figure per session is still valid. The total for 10,000 is then a projection and is labelled as one.
- Native garbage grows in the later phases and the guard ends the process. The memory results are already printed. Repeat with a larger margin.
- The full heap makes the collector run often, which slows the scene thread. The report prints collection time per phase, so a slow phase can be explained.
- The laptop gets hot and slows down. The state write runs three times, and the environment lines are printed at the start and at the end.
- `Producer.events` keeps 64 events and drops the oldest. The run ends at the first event, so a lost one changes nothing.
- A real app draws before it acknowledges, about one frame later. The fake app answers at once, so frames per second are the most the thread can do, not what phones would ask for.

## 12. Rejected alternatives

| Alternative | Why not |
|---|---|
| Extend `LiveScreenMemoryScaleTest` | It has no session, codec or connection, and `plan.md`, `quickstart.md` and T103 all name `loadTest` |
| `InMemoryConnection.pair()` from `core-testing` | It needs a collecting coroutine for each client, 10,000 more, which would be counted as server memory |
| The real `ConsumerSession` | It lives in `consumer`, and it would hold a decoded document per session |
| Clients in a second process over a socket | It adds a transport and its buffers to the numbers. Network cost is out of scope |
| A new module | `producer` and T103 already name the place, and a source set is enough |
| The full run inside Gradle | The Gradle daemon alone may use 3 GB (`gradle.properties:2`), about 1,000 sessions |
| A collector other than G1 | A server gets G1 by default on this machine, and P47 used it |

No ADR is needed: nothing shipped changes, and no library is added.

## 13. Slices

Paths are under `producer/src/loadTest/kotlin/dev/tonholo/ssrcompose/producer/load/` unless they say otherwise. Each slice leaves `main` working. All tests run in `loadHarnessTest`, use `// Arrange`, `// Act` and `// Assert`, and are seen failing first.

### Slice 0: a first figure with no code

The engineering manager runs this on the laptop. It can share the machine if about 15 GB are free, since the drawn scenario alone needs about 8.

```sh
./gradlew :producer:scaleTest --tests '*LiveScreenMemoryScaleTest'
```

The lines that start with `MEMORY live | per screen` give heap and native memory per `LiveScreen` on merged code, which no document records today. It does not include the session.

### Slice 1: sessions, stages and memory

Goal: the figure per served session, and a run that stops safely.

Files, about 700 lines:

- `producer/build.gradle.kts`: the source set and the three tasks of section 2.
- `SessionLoad.kt` (main), `LoadSettings.kt`, `LoadReport.kt`.
- `LoadProducer.kt`: the producer, with the screens `rows` and `empty`, and the shared counter, a `MutableIntState` it owns so that tests do not share one. `LoadScreens.kt`: the content of the screens.
- `LoadIntroduction.kt`, `LoadClient.kt`, `HeldSessions.kt`.
- `MemoryStages.kt`: `class MemoryStages(readMemory: () -> ProcessMemory = ProcessMemory::settled)`, with `fun slope(): ScreenCost` and `fun projection(availableKb: Long): Projection`.
- `StopRule.kt`: `fun stopBefore(nextStage: Int): StopReason?`.
- `producer/src/test/.../memory/MemoryScreen.kt`: `FiftyRows` becomes `internal`. `ProcessMemory.kt`: add `fun swappedKb(): Long?`.

Tests first:

| Test | Break that must fail it |
|---|---|
| 1. given the rows screen, when a client connects, then it shows the rows of its own number | Take the number from a constant in the screen |
| 2. given a shown screen, when a state it reads changes, then the client gets a second screen | Do not send `ScreenApplied` |
| 3. given a screen with another session's number, when the client gets it, then it reports a problem | Skip the number check |
| 4. given stages where the first one has a one-off cost, when the slope is taken, then that cost is not in it | Divide the total by the session count |
| 5. given a live heap that the next stage would fill past its share, when asked, then the ramp stops for the heap | Return no reason |
| 6. given a run that a guard stops after two stages, when it ends, then both stages were reported with a figure per session | Print only at the end |
| 7. given a screen the producer does not have, when a client opens it, then the run reports a problem | Ignore `ScreenUnavailable` |
| 8. given an unknown argument, when settings are read, then it is refused by name | Ignore unknown keys |

Tests 4 to 6 pass memory readings in and collect no garbage.

Depends on: nothing. Goes stale: `quickstart.md:177` starts to work, but its "Expected" text describes T103. Land "Text to land" with this slice.

After it merges: a small run, a run with `screen=empty`, and one full ramp when the laptop is free. That ramp answers the memory half of SC-011 without waiting for slices 2 to 5.

### Slice 2: arrivals and new screens per second

Goal: time to first screen at a stated rate, and the rate the scene thread can hold.

Files, about 500 lines:

- `ArrivalSchedule.kt`: `fun dueAfter(index: Int): Duration`.
- `Latencies.kt`: `class Latencies(capacity: Int)` with `record(index, nanos)` and `percentile(share: Double): Duration`, nearest rank.
- `PhaseMeter.kt`: `suspend fun <T> metered(name: String, block: suspend () -> T): T`, which prints the common line of section 4.
- `FirstScreenVerdict.kt`: the two SC-005 lines.
- `HeldSessions.kt`: `suspend fun openAtRate(count: Int, rate: Int): Latencies` and `suspend fun openAtOnce(count: Int): Latencies`.

Tests first:

| Test | Break that must fail it |
|---|---|
| 1. given a producer slower than the arrivals, when sessions arrive at a rate, then each time counts from when the session was due | Take the start when `serve` is launched |
| 2. given times of 1 to 100 ms, when the 99th percentile is read, then it is 99 ms | Return the maximum |
| 3. given a 99th percentile of one second, when judged, then SC-005 cannot hold at this rate | Compare with "greater than" |
| 4. given work on another thread, when a phase is metered, then the scene thread's time does not include it | Read the process time |

Test 1 uses a `FakeProducer : Producer` with a fixed delay and `runTest` virtual time, so `HeldSessions` takes its `TimeSource` as a parameter.

Depends on slice 1.

### Slice 3: hold and one state write

Goal: the cost of a write that every screen reads, and proof that idle sessions do nothing.

Files, about 350 lines: `HoldPhase.kt` and `StateWritePhase.kt`. They write the counter that the rows screen has shown since slice 1. The time limit of a write is 30 seconds plus 20 ms per session.

Tests first:

| Test | Break that must fail it |
|---|---|
| 1. given ten sessions that read one state, when it is written once, then the round ends when all ten have the new value | End at the first answer |
| 2. given a session that stops acknowledging, when the state is written twice, then the second round ends at its limit and says one is missing | Wait with no limit |
| 3. given idle sessions, when they are held, then no frame is counted | Write the counter during the hold |

Depends on slices 1 and 2 (`PhaseMeter`, `Latencies`).

### Slice 4: frames per second (#223)

Goal: how many frames the scene thread holds, how they are shared, and whether a new session still gets its first screen.

Files, about 300 lines: `AnimationPhase.kt`, and `LoadScreen.Animated`, whose first row changes one text in a `LaunchedEffect` that loops on `withFrameNanos`. Held sessions switch with `LoadClient.open(LoadScreen.Animated)` and switch back after the phase. The report also counts compositions with a `SideEffect`, to show frames that were rendered and not sent.

Tests first:

| Test | Break that must fail it |
|---|---|
| 1. given two animating sessions, when frames are counted, then each session has its own count above one | Do not change the text on each frame |
| 2. given a counted phase, when it ends, then the sessions are back on the rows screen and send nothing more | Leave the animating screen open |

Depends on slices 1 and 2. #223 can be decided from its numbers. This slice changes no scheduling.

### Slice 5: first screen with app components

R:1806 and R:3391 say this load test also covers the extra round trip of a screen with app components. The brief does not name it, so it comes last and can be dropped without touching the others.

Files, about 250 lines: `LoadScreen.Components`, 50 rows that each hold one `ConsumerComponent`. The client answers a pending screen with `ComponentMeasured`, 120 x 40 dp for every component, and then `ScreenApplied(shown = false)`. The first screen is then the first one that is not pending.

| Test | Break that must fail it |
|---|---|
| given a screen with app components, when a client reports their sizes, then its first screen is the one that is not pending | Count the pending screen as the first |

Depends on slice 2.

### Slice 6: the full run and the record

No code. Run section 9 on the laptop and fill the table in "Text to land". If fewer than 10,000 sessions fit, stop and bring owner decision 1.

Depends on slices 1 to 4 and on the owner's time slot. T129's contract tests and emulator look are other work, so this slice alone does not close #386.

## 14. Validation checklist

1. `loadTest`, `loadTestArgs` and `loadHarnessTest` exist. Only `loadHarnessTest` is in `check`.
2. `producer/src/loadTest` imports nothing from `producer.internal` but `SCENE_THREAD_NAME`, and copies no class from `producer/src/test`.
3. `LoadClient` implements `Connection`, starts no coroutine, takes the time before it decodes, and keeps no frame or document.
4. Every wait in the harness has a limit and names how many sessions are missing.
5. Each stage prints heap, native, resident, swap, available memory and the slope, before the next stage.
6. A projection is always labelled as one.
7. The stop reasons are memory of the machine, swap and heap. Each leads to the later phases, not to a lost report.
8. Time to first screen starts at the due time.
9. No line of the report says SC-005 is met.
10. The SC-011 line names one catalog version and leaves the ten versions to T103.
11. The scene thread's time comes from its own thread clock, and the client's share is printed for each phase.
12. `producer/src/main` has no change.
13. R20 has the measured table with the date, the commit, the heap size, the rate, the governor and the load average.

## 15. Unproven

| What | How it is settled | Who waits |
|---|---|---|
| `scaleTest` passes on merged code. Its child JVM gets no `ssrcompose.layoutlib.home`, so layoutlib unpacks into the user's cache folder | Slice 0's command. Yes: the test passes and prints `MEMORY live`. No: it prints the child's error | Nobody |
| `associateWith(test)` gives the load test `test`, `main`, Skiko and layoutlib. Read in the plugin's source, not run | The probe below | The rest of slice 1 |
| Memory per served session with the layoutlib text engine | Slice 1's small run | The heap size of the full run |
| 10,000 sessions fit on the laptop | The full ramp after slice 1. Yes: `sessions=10000` with no swap. No: a stop reason and a count | Slice 6 |
| How long 10 collections of an 11 GB heap take | The same run prints it per stage | Nobody |
| The client's share of processor time stays under 10% | Printed from slice 2 on | How far to trust the times |
| The native garbage of the later phases fits in the margin | The full run ends with status 0 or 1, not 3 | Slice 6 |

The probe for `associateWith(test)`, which is also the first commit of slice 1. In `producer/build.gradle.kts`:

```kotlin
val loadTest: SourceSet = sourceSets.create("loadTest")

kotlin {
    target.compilations.named("loadTest") {
        associateWith(target.compilations.getByName("test"))
    }
}

tasks.register<JavaExec>("loadProbe") {
    classpath = loadTest.runtimeClasspath
    mainClass = "dev.tonholo.ssrcompose.producer.load.ProbeKt"
}
```

In `Probe.kt`:

```kotlin
package dev.tonholo.ssrcompose.producer.load

import dev.tonholo.ssrcompose.producer.Producer
import dev.tonholo.ssrcompose.producer.memory.ProcessMemory

fun main() {
    Producer { catalog(version = "1") { screen(name = "rows") { } } }
    println("PROBE ${ProcessMemory.residentKb()}")
}
```

Run `./gradlew :producer:loadProbe`. A `PROBE` line with a number means yes: it compiled against an internal class of `test`, and Skiko and layoutlib started. An "unresolved reference" or "cannot access" error means the association does not reach `test`. "Could not load Skiko" means the runtime dependencies are missing; then add `configurations["loadTestRuntimeOnly"].extendsFrom(configurations.testRuntimeOnly.get())`.

## 16. Owner decisions

1. What happens to SC-011 if 10,000 sessions do not fit on the laptop. Options: keep SC-011 and open work on memory per session; state it for a machine size, such as sessions per GB; or accept a lower number on the laptop. More processes on one machine do not help, since memory is what runs out. Recommendation: decide nothing now. Take the figure from the ramp after slice 1, then choose between the first two. If the ramp stops only because of the 3 GiB reserve, also decide whether SC-011 needs that reserve.
2. The time slots. Recommendation: one of about 60 minutes after slice 1, for the memory ramp, and one of 90 minutes for slice 6.
3. T103's 100 ms from a write to the new screen (`tasks.md:330`). It cannot hold for a write that all 10,000 screens read: about 31 seconds by the arithmetic of section 7. Recommendation: apply the 100 ms to a write that one screen reads while 10,000 are open, and only report the write that every screen reads. This is a change to a task, not to `spec.md`.
4. Which first-screen time counts for SC-005. The spec gives no percentile. Recommendation: p99 per stage, with the maximum printed beside it.

## 17. Text to land

### In `specs/001-consumer-catalog-bridge/research.md`, R20, a new section "Load test (T129)" before "Probes"

> The load test serves real sessions through `Producer.serve` in one JVM. Each app is faked by an object that is its own `Connection`: it introduces itself, opens the 50-row screen, decodes each `Screen`, checks that it carries its own number, and acknowledges it. It uses no coroutine of its own.
>
> Sessions open in stages. After each stage, arrivals stop, garbage is collected, and heap, native memory and swap are read. The figure per session is the slope between the first and the last stage, so one-off costs are not in it. The ramp stops when the machine has 3 GB left, when the process has memory in swap, or when the next stage would fill the heap past 85%.
>
> Time to first screen counts from when a session was due to arrive until the producer hands the first `Screen` to the connection. It has no network, decoding on the device or drawing in it. It can show that SC-005 cannot hold at an arrival rate, and never that it holds.
>
> The load test covers SC-011 for one catalog version. T103 adds the ten versions and the hostile session.
>
> Results: not run yet.
>
> | Number | Result |
> |---|---|
> | Date, commit, machine, governor, load average at start and end | |
> | Heap size, arrival rate, stage size | |
> | Sessions held, and why the ramp stopped | |
> | Heap and native memory per session | |
> | The same with an empty screen | |
> | Memory in use after a collection, and memory held by the process | |
> | Time to first screen: p50, p95, p99, maximum | |
> | New screens per second | |
> | Frames per second with 1, 2, 4, 8, 16 and 32 animating screens | |
> | One state write that every screen reads: median, p95 and last session | |

### In `specs/001-consumer-catalog-bridge/quickstart.md`, section 8, in place of the text after the command

> By default this opens 300 sessions of a 50-row screen and reports the memory each one takes. It is safe to run while the machine does other work, but its times are then not valid. It needs `-PloadHeap` and `-PloadArgs` for other sizes. The run with 10,000 sessions needs the machine alone; research.md R20, "Load test (T129)", says how it measures and what it found. The ten catalog versions and the session that sends invalid data come with T103. Until those runs are recorded, 10,000 sessions is a target and not a fact.

### In `specs/001-consumer-catalog-bridge/plan.md`, line 148, after `loadTest/`

> `# fake apps, phases and report of the load test (research.md R20)`

### For the engineering manager, in `tasks.md`

T103 says "Add a `loadTest` source set and task" and names `SessionLoadTest.kt`. After slice 1 it should say "Add to the `loadTest` source set of T129". The program is `load/SessionLoad.kt`.

## 18. Wrong or imprecise lines in the brief

- `plan.md:148` names only the folder `loadTest/`. The command is only in `quickstart.md:177`.
- "20 to 22 ms" per new 50-row screen is P17, on a Mac under load with a drawn scene, not the laptop and not merged code. On the laptop P38 measured 7.9 ms laid out only, and P47 opened 61 sessions a second, both before the layoutlib text engine.
- "About 27 GB" is live memory only. With room for the collector and the process base it is about 29 GiB, which is 30.5 million KB.
