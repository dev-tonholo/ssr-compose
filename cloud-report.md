# Load test, slice 1: sessions, stages and memory (#386, T129)

## Result

Slice 1 is built on `test/386/load-sessions`. With the `rows` screen a session costs 822 KB of live heap and 296 KB of native memory (300 sessions, slope from stage 1). The design expects 1,105 KB and 1,673 KB, so nothing is over twice the expected cost. This says nothing about SC-011.

`main` does not compile its `producer` tests. `ProducerSessionDeviceTest.kt:25` declares `private const val HOME`, and `SessionScreenFixtures.kt:54` declares `internal const val HOME`, in the same package. It came with `0f7722c` and was still there at `91146ab`, where the CI `Build` check also fails.

## Base and commits

The base is `b233fb2`, the parent of `0f7722c` and the newest `main` commit that compiles. Nothing else was changed to get around the break.

- `d1bb26b` build(producer): add the load test source set and its settings
- `22057de` test(producer): add the fake app of the load test
- `586ad9d` test(producer): read the memory of the load test in stages
- `c1c8525` test(producer): run the load test in stages and report each one
- `2abf3c4` test(producer): keep system properties out of the load test report
- `4fd8d59` docs(spec): describe the first load test slice

The last code commit is `2abf3c4`. The branch tip `4fd8d59` adds docs only.

When the branch is rebased onto newer `main`, delete the line "Not built yet (T103): there is no `loadTest` task." from `quickstart.md` section 8. Newer `main` added it, the merge is clean, and the merged text then contradicts itself.

## Small runs

4 cores, 16 GB, no swap. `free -m` showed about 11,000 MB available before each run. Other figures: the program's own "available" line. The load average was about 1, so times are not valid. Both runs used the default heap of 2g and the default floor, margin and resident limit.

`./gradlew :producer:loadTest -PloadArgs="sessions=300 stage=100"`, exit 0:

```text
LOAD java 25.0.5.1, processors 4, governor unknown, load average 0.9267578125
LOAD jvm flags: [-XX:+UseG1GC, -XX:+AlwaysPreTouch, -XX:NativeMemoryTracking=summary, -XX:+ExitOnOutOfMemoryError, --enable-native-access=ALL-UNNAMED, -Xms2g, -Xmx2g, -XX:+UnlockDiagnosticVMOptions, -XX:DisableIntrinsic=_base64_encodeBlock,_base64_decodeBlock]
LOAD allocator: MALLOC_ARENA_MAX=unset, MALLOC_TRIM_THRESHOLD_=unset, MALLOC_MMAP_THRESHOLD_=unset, LD_PRELOAD=unset
LOAD available 9022828 KB, swap in use by this process 0 KB
LOAD base: heap used 17897 KB, heap committed 2097152 KB, resident 2330732 KB, JVM native outside the heap 168209 KB, available 8951516 KB
LOAD stage 1: 100 sessions; resident before collection 2366552 KB, read in 2609 ms
LOAD stage 1: heap used 98985 KB, heap committed 2097152 KB, resident 2367344 KB, JVM native outside the heap 186699 KB, swap 0 KB, available 8915748 KB
LOAD stage 1: per session live heap 810 KB, native 366 KB (of which the JVM tracks 184 KB), together 1176 KB (from the base, one-off costs included)
LOAD stage 1: in use after a collection 369177 KB, held by the process 2367344 KB
LOAD stage 1: projected, not measured: 3332 sessions fit with 6500 MB kept free; heap for 3332 sessions: 3122 MB
LOAD stage 2: 200 sessions; resident before collection 2399136 KB, read in 2943 ms
LOAD stage 2: heap used 181346 KB, heap committed 2097152 KB, resident 2399944 KB, JVM native outside the heap 169093 KB, swap 0 KB, available 8886264 KB
LOAD stage 2: per session live heap 823 KB, native 326 KB (of which the JVM tracks -176 KB), together 1149 KB (from stage 1)
LOAD stage 2: in use after a collection 484138 KB, held by the process 2399944 KB
LOAD stage 2: projected, not measured: 3394 sessions fit with 6500 MB kept free; heap for 3394 sessions: 3230 MB
LOAD stage 3: 300 sessions; resident before collection 2426800 KB, read in 3354 ms
LOAD stage 3: heap used 263454 KB, heap committed 2097152 KB, resident 2426724 KB, JVM native outside the heap 169700 KB, swap 0 KB, available 8853756 KB
LOAD stage 3: per session live heap 822 KB, native 296 KB (of which the JVM tracks -84 KB), together 1118 KB (from stage 1)
LOAD stage 3: in use after a collection 593026 KB, held by the process 2426724 KB
LOAD stage 3: projected, not measured: 3477 sessions fit with 6500 MB kept free; heap for 3477 sessions: 3305 MB
LOAD held 300 of 300 sessions with the rows screen; the ramp did not stop early
LOAD java 25.0.5.1, processors 4, governor unknown, load average 1.3134765625
LOAD jvm flags: [-XX:+UseG1GC, -XX:+AlwaysPreTouch, -XX:NativeMemoryTracking=summary, -XX:+ExitOnOutOfMemoryError, --enable-native-access=ALL-UNNAMED, -Xms2g, -Xmx2g, -XX:+UnlockDiagnosticVMOptions, -XX:DisableIntrinsic=_base64_encodeBlock,_base64_decodeBlock]
LOAD allocator: MALLOC_ARENA_MAX=unset, MALLOC_TRIM_THRESHOLD_=unset, MALLOC_MMAP_THRESHOLD_=unset, LD_PRELOAD=unset
LOAD available 8853756 KB, swap in use by this process 0 KB
LOAD machine not idle, times not valid
LOAD SC-011 not checked: the run asked for fewer than 10000 sessions
```

`./gradlew :producer:loadTest -PloadArgs="sessions=300 stage=100 screen=empty"`, exit 0:

```text
LOAD java 25.0.5.1, processors 4, governor unknown, load average 1.3134765625
LOAD jvm flags: [-XX:+UseG1GC, -XX:+AlwaysPreTouch, -XX:NativeMemoryTracking=summary, -XX:+ExitOnOutOfMemoryError, --enable-native-access=ALL-UNNAMED, -Xms2g, -Xmx2g, -XX:+UnlockDiagnosticVMOptions, -XX:DisableIntrinsic=_base64_encodeBlock,_base64_decodeBlock]
LOAD allocator: MALLOC_ARENA_MAX=unset, MALLOC_TRIM_THRESHOLD_=unset, MALLOC_MMAP_THRESHOLD_=unset, LD_PRELOAD=unset
LOAD available 9025060 KB, swap in use by this process 0 KB
LOAD machine not idle, times not valid
LOAD base: heap used 17381 KB, heap committed 2097152 KB, resident 2295256 KB, JVM native outside the heap 162569 KB, available 8994564 KB
LOAD stage 1: 100 sessions; resident before collection 2331232 KB, read in 2238 ms
LOAD stage 1: heap used 23443 KB, heap committed 2097152 KB, resident 2331908 KB, JVM native outside the heap 158144 KB, swap 0 KB, available 8954244 KB
LOAD stage 1: per session live heap 60 KB, native 366 KB (of which the JVM tracks -44 KB), together 426 KB (from the base, one-off costs included)
LOAD stage 1: in use after a collection 258199 KB, held by the process 2331908 KB
LOAD stage 1: projected, not measured: 10173 sessions fit with 6500 MB kept free; heap for 10000 sessions: 710 MB
LOAD stage 2: 200 sessions; resident before collection 2365600 KB, read in 2283 ms
LOAD stage 2: heap used 29038 KB, heap committed 2097152 KB, resident 2365856 KB, JVM native outside the heap 159582 KB, swap 0 KB, available 8922492 KB
LOAD stage 2: per session live heap 55 KB, native 339 KB (of which the JVM tracks 14 KB), together 394 KB (from stage 1)
LOAD stage 2: in use after a collection 297742 KB, held by the process 2365856 KB
LOAD stage 2: projected, not measured: 11006 sessions fit with 6500 MB kept free; heap for 10000 sessions: 652 MB
LOAD stage 3: 300 sessions; resident before collection 2394260 KB, read in 2325 ms
LOAD stage 3: heap used 34596 KB, heap committed 2097152 KB, resident 2394888 KB, JVM native outside the heap 167254 KB, swap 0 KB, available 8894772 KB
LOAD stage 3: per session live heap 55 KB, native 314 KB (of which the JVM tracks 45 KB), together 369 KB (from stage 1)
LOAD stage 3: in use after a collection 332332 KB, held by the process 2394888 KB
LOAD stage 3: projected, not measured: 11734 sessions fit with 6500 MB kept free; heap for 10000 sessions: 652 MB
LOAD held 300 of 300 sessions with the empty screen; the ramp did not stop early
LOAD java 25.0.5.1, processors 4, governor unknown, load average 1.08935546875
LOAD jvm flags: [-XX:+UseG1GC, -XX:+AlwaysPreTouch, -XX:NativeMemoryTracking=summary, -XX:+ExitOnOutOfMemoryError, --enable-native-access=ALL-UNNAMED, -Xms2g, -Xmx2g, -XX:+UnlockDiagnosticVMOptions, -XX:DisableIntrinsic=_base64_encodeBlock,_base64_decodeBlock]
LOAD allocator: MALLOC_ARENA_MAX=unset, MALLOC_TRIM_THRESHOLD_=unset, MALLOC_MMAP_THRESHOLD_=unset, LD_PRELOAD=unset
LOAD available 8894772 KB, swap in use by this process 0 KB
LOAD machine not idle, times not valid
LOAD SC-011 not checked: the run asked for fewer than 10000 sessions
```

Two more runs checked the ways the program is used:

- `./gradlew :producer:loadTest -PloadHeap=256m -PloadArgs="sessions=1000 stage=100"`, exit 0. It printed `LOAD held 200 of 1000 sessions with the rows screen; the ramp stopped for heap`.
- `./gradlew :producer:loadTestArgs`, exit 0, then `java -Xms2g -Xmx2g @producer/build/load-test/java.args sessions=200 stage=100`, exit 0. It held 200 of 200.

## Commands

| Command | Exit |
|---|---|
| `./gradlew :producer:loadHarnessTest :producer:detekt` on the last code state | 0 |
| `./gradlew :producer:loadTest` (the runs above) | 0 |
| `./gradlew :producer:loadTestArgs` | 0 |
| `./gradlew check --dry-run` (lists `loadHarnessTest`, not `loadTest`) | 0 |
| `./gradlew :producer:check`, on the branch tip | 0 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |
| `git grep -n "producer.internal" -- producer/src/loadTest` | 1, no match |
| `./gradlew build -x functionalTest --continue --configuration-cache`, on the branch tip, 4 min 22 s | 1, only the known root failure below |

## Tests: red, then red again under a break

Each break was undone with the reverse edit or by restoring the file, and the tests passed again.

The eight tests of the slice, numbered as in the design:

| Test | First red | Break | Failure under the break |
|---|---|---|---|
| 1, own rows | `TimeoutCancellationException`, client answered nothing | screen uses number times 0 | `session ... got a row that is not its own`, raised by the fake listener |
| 2, second screen | `TimeoutCancellationException` | `ScreenApplied` not queued | `TimeoutCancellationException` |
| 3, other number | `TimeoutCancellationException` | number check skipped | got a screen instead of a problem (`FakeClientListener.kt:25`) |
| 4, one-off cost | `AssertionFailedError` | slope from the base | `expected: <1000> but was: <1025>` |
| 5, heap stop | `AssertionFailedError` | heap gives no reason | `expected: <Heap> but was: <null>` |
| 6, stopped run | `AssertionFailedError` | stages printed only at the end | `Collection <[]>, element <stage 1>` |
| 7, missing screen | `TimeoutCancellationException` | `ScreenUnavailable` ignored | `TimeoutCancellationException` |
| 8, unknown argument | `AssertionFailedError` at `LoadSettingsTest.kt:14` | unknown keys ignored | `AssertionFailedError` at `LoadSettingsTest.kt:14` |

Four tests more than the design, for behaviour it describes and did not list a test for:

| Test | Break | Failure |
|---|---|---|
| projection of sessions and heap | reserve left out | `expected sessionsFit=1000, heapMb=1092, but was 1250, 1336` |
| a refused app ends the run with status 1 | problem returns 0 | `AssertionFailedError` at `LoadRunTest.kt:37` |
| small run says SC-011 not checked | asked count ignored | verdict said "not met" instead |
| 10,000 held says SC-011 met for one version | `>=` made `>` | verdict said "not met" instead |

First red output:

```text
LoadSettingsTest > given an unknown argument, when settings are read, then it is refused by name() FAILED
    org.opentest4j.AssertionFailedError at LoadSettingsTest.kt:14
LoadClientTest > given a screen the producer lacks, when a client opens it, then the run reports a problem() FAILED
    kotlinx.coroutines.TimeoutCancellationException at CoroutineDebugging.kt:42
LoadClientTest > given a screen with another session's number, when the client gets it, then it reports a problem() FAILED
    kotlinx.coroutines.TimeoutCancellationException at CoroutineDebugging.kt:42
LoadClientTest > given the rows screen, when a client connects, then it shows the rows of its own number() FAILED
    kotlinx.coroutines.TimeoutCancellationException at CoroutineDebugging.kt:42
LoadClientTest > given a shown screen, when a state it reads changes, then the client gets a second screen() FAILED
    kotlinx.coroutines.TimeoutCancellationException at CoroutineDebugging.kt:42
MemoryStagesTest > given stages where the first one has a one-off cost, when the slope is taken, then that cost is not in it() FAILED
    org.opentest4j.AssertionFailedError at MemoryStagesTest.kt:23
MemoryStagesTest > given measured stages, when projected, then the sessions fit beside the reserve and a fuller heap() FAILED
    org.opentest4j.AssertionFailedError at MemoryStagesTest.kt:44
StopRuleTest > given a heap the next stage would overfill, when asked, then the ramp stops for the heap() FAILED
    org.opentest4j.AssertionFailedError at StopRuleTest.kt:19
LoadRunTest > given a producer that refuses the app, when the run ends, then it failed and says why() FAILED
    org.opentest4j.AssertionFailedError at LoadRunTest.kt:37
LoadRunTest > given a guard that ends a run after two stages, when it ends, then both stages were reported() FAILED
    org.opentest4j.AssertionFailedError at LoadRunTest.kt:21
SessionsVerdictTest > given 10,000 held with no swap, when judged, then SC-011 is met for one catalog version() FAILED
    org.opentest4j.AssertionFailedError at SessionsVerdictTest.kt:16
SessionsVerdictTest > given a small run that held all it asked, when judged, then SC-011 is not checked() FAILED
    org.opentest4j.AssertionFailedError at SessionsVerdictTest.kt:28
```

## Differences from the design

- `rate` is not an argument yet, so it is refused. Slice 2 adds it with the arrival schedule. Section 9's command needs it.
- The fake app does not take the time before it decodes, and the client's share of processor time is not measured. Both belong to slice 2.
- `LoadClient.open` is private. Slice 4 needs it public.
- The `jvm flags` line leaves out every `-D` system property. On this machine they held proxy addresses and paths.
- `MemoryStages.projection` also takes the reserve.
- The landed text in `research.md` says time to first screen is not measured yet, and that the 3 GB reserve is the full run's. The default run keeps 6,500 MB free. The results table was left out.
- The `T103` note in the design's "Text to land" was applied to `tasks.md`.
- Outside `loadTest`, test code changed only in visibility (`FiftyRows`, `SCREEN_ROWS`, the guard defaults, `allocatorVariables`) and in the new `ProcessMemory.swappedKb()`.
- The source set has about 1,120 lines, about 360 of them tests and test helpers. The design said about 700.

## Skipped

- A run with 10,000 sessions, and any claim about SC-011.
- The one failure of the full check is `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache", which fails because the machine runs as root. It is ignored.
- Anything that needs a device.
- No dependency was added, so `add-dependency` was not needed.

## Noticed and not changed

- The stop reasons "machine memory" and "swap" have no test and were not seen in a run. Only the heap stop was.
- The first stage has no heap check, because there is no cost per session yet. A heap too small for one stage ends the JVM.
- The native figure moves between runs (296 to 366 KB per session) and the JVM-tracked part is sometimes negative. 300 sessions are too few for it.

## Open questions

- Which base should this merge on? Choice taken: `b233fb2`. The `HOME` clash on `main` needs its own fix.
- The default floor of 6,000 MB comes from the shared laptop. Choice taken: kept, as the design says.
