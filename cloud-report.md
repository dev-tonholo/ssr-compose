# Repair of the load test, slice 1 (#386, T129)

## Result

The nine findings of the review are repaired on `crew/386-load-sessions-repair`. The full check fails only on the known root test. The 20 harness runs had no failure.

The last code commit is `85b3e55`. The head is `3394def`, which adds documents only. The base is `main` at `8cc24efb`.

## Commits

First pull request, unchanged from the base branch, same hashes:

- `4f265db` build(producer): add the load test source set and its settings
- `1f1ad3e` test(producer): add the fake app of the load test
- `1b11442` test(producer): read the memory of the load test in stages

Second pull request:

- `1a93cbb` test(producer): run the load test in stages and report each one (holds all the code repairs)
- `85b3e55` test(producer): keep system properties out of the load test report (content unchanged)
- `3394def` docs(spec): describe the first load test slice (holds the document repairs)

`git diff --shortstat` gives 673 changed lines for the first one and 770 for the second one.

## Findings

| # | Commit | Repair | Test that guards it |
|---|---|---|---|
| 1 | `1a93cbb` | The test asserts on `CatalogVersionNotSupported` | `given a producer that refuses the app, when the run ends, then it failed and says why` |
| 2 | `1a93cbb` | Only the `rows` screen can meet SC-011 | `given 10,000 held with the empty screen, when judged, then SC-011 is not checked` |
| 3 | `1a93cbb` | The verdict says whether the check failed, and the run returns 1 | `given a full run that a guard stops short, when it ends, then it failed for SC-011`; `given a small run that a guard stops short, when it ends, then it did not fail` |
| 4 | `1a93cbb` | A `CancellationException` end is a problem unless the harness closed the session | `given a session that cancels itself, when the run ends, then it failed for it` |
| 5 | `1a93cbb` | Two tests added | `given a session that stops being served, when the run ends, then it failed for it`; `given 10,000 held that swapped, when judged, then SC-011 is not met` |
| 6 | `3394def` | One sentence in `research.md` | none, it is a document |
| 7 | `1a93cbb`, `3394def` | Per-session line beside the budget, and a line that says what is not checked | `given two stages, when reported, then each gives its memory in use per session from the base`; no test for the fixed text of the closing line, which would only pin a constant |
| 8 | `1a93cbb` | `count` leaves ended sessions out | `given a session that ended early, when the run ends, then it is not counted as held` |
| 9 | `3394def` | The "Not built yet" line is gone | none, it is a document |

Finding 1, why the name is in both texts: `LoadClient.receive` reports `was refused: ${answer.kind}`, and `ProducerEvent.Refused` is a data class with a `kind` property, so its text holds `kind=CatalogVersionNotSupported`.

## Red before the code

Run with `./gradlew :producer:loadHarnessTest --rerun`, exit 1, 20 tests, 6 failed. A bare `SessionsVerdict` type that never fails was added first, so that the tests compile.

- self-cancel: `expected: <1> but was: <0>`
- full run stopped short: `expected: <1> but was: <0>`
- ended not counted: the lines did not contain `held 2 of 20`
- per session: the lines did not contain `stage 1: in use after a collection 3333 KB per session`
- empty screen: `SC-011 met for one catalog version; ...` does not contain `SC-011 not checked: the empty screen`
- swapped: `Expected value to be true.`

The refused-app test, the stops-being-served test and the small-run test pass without the repair, because they guard behaviour that already held. Their red is under the breaks below.

## Red under a break

Each break was made alone, `loadHarnessTest --rerun` exited 1, and the break was undone with the reverse edit.

| Break | Failing test and message |
|---|---|
| The `PROBLEM` line drops its text | refused app: missing `CatalogVersionNotSupported` (also both ended-early tests) |
| The run never fails for the verdict | full run stopped short: `expected: <1> but was: <0>` |
| Any early stop fails the run | small run stopped short: `expected: <0> but was: <1>` |
| `ended` never reports | stops being served and self-cancel: `expected: <1> but was: <0>`; not counted: missing `held 2 of 20` |
| `CancellationException` ignored again | self-cancel: `expected: <1> but was: <0>` |
| `count` is `held.size` again | not counted: missing `held 2 of 20` |
| The per-session figure comes from the slope | per session: missing `stage 2: ... 2166 KB per session` |
| The swap condition is always true | swapped: missing `SC-011 not met` |
| The screen is ignored | empty screen: missing `SC-011 not checked: the empty screen` |

The first round of breaks found a race in my own new test. The session could end before or after the run asked for the next one, so the held number varied and the `held.size` break passed once. `FakeEndingProducer` now ends the session only once the next one is being served. All breaks were then run again.

## Commands

| Command | Exit |
|---|---|
| `./gradlew :producer:loadHarnessTest --rerun` on the base | 0 |
| `./gradlew :producer:check` on each of the six commits, one by one | 0 each |
| `./gradlew build -x functionalTest --continue --configuration-cache` on the head | 1, only `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache" (root) |
| `./gradlew :producer:loadHarnessTest --rerun`, 20 times on the head | 0 each, 0 failures |
| `./gradlew :producer:loadTest -PloadArgs="sessions=300 stage=100"` | 0, held 300, SC-011 not checked |
| `./gradlew :producer:loadTest -PloadHeap=256m -PloadArgs="sessions=10000 stage=100"` | 1, build failed, held 200, SC-011 not met |
| `./gradlew :producer:loadTest -PloadArgs="sessions=10000 stage=2500 screen=empty"` | 0, held 3525, SC-011 not checked |
| the same with `floor=1500 margin=1500` added | 0, held 10000, SC-011 not checked |
| `python3 .ai/scripts/check-links.py` |  0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

## Printed lines

The machine was not idle, so no time here is valid.

The run with 300 sessions:

```text
LOAD java 25.0.5.1, processors 4, governor unknown, load average 2.5830078125
LOAD jvm flags: [-XX:+UseG1GC, -XX:+AlwaysPreTouch, -XX:NativeMemoryTracking=summary, -XX:+ExitOnOutOfMemoryError, --enable-native-access=ALL-UNNAMED, -Xms2g, -Xmx2g, -XX:+UnlockDiagnosticVMOptions, -XX:DisableIntrinsic=_base64_encodeBlock,_base64_decodeBlock]
LOAD allocator: MALLOC_ARENA_MAX=unset, MALLOC_TRIM_THRESHOLD_=unset, MALLOC_MMAP_THRESHOLD_=unset, LD_PRELOAD=unset
LOAD available 7677772 KB, swap in use by this process 0 KB
LOAD machine not idle, times not valid
LOAD base: heap used 17797 KB, heap committed 2097152 KB, resident 2333156 KB, JVM native outside the heap 168053 KB, available 7600496 KB
LOAD stage 1: 100 sessions; resident before collection 2384812 KB, read in 2780 ms
LOAD stage 1: heap used 98407 KB, heap committed 2097152 KB, resident 2385484 KB, JVM native outside the heap 192968 KB, swap 0 KB, available 7542060 KB
LOAD stage 1: per session live heap 806 KB, native 523 KB (of which the JVM tracks 249 KB), together 1329 KB (from the base, one-off costs included)
LOAD stage 1: in use after a collection 386739 KB, held by the process 2385484 KB
LOAD stage 1: in use after a collection 1329 KB per session with the one-off costs, budget 2867 KB (reported, not checked)
LOAD stage 1: projected, not measured: 2067 sessions fit with 6500 MB kept free; heap for 2067 sessions: 1935 MB
LOAD stage 2: 200 sessions; resident before collection 2418564 KB, read in 3367 ms
LOAD stage 2: heap used 179983 KB, heap committed 2097152 KB, resident 2419060 KB, JVM native outside the heap 183216 KB, swap 0 KB, available 7506784 KB
LOAD stage 2: per session live heap 815 KB, native 335 KB (of which the JVM tracks -97 KB), together 1150 KB (from stage 1)
LOAD stage 2: in use after a collection 501891 KB, held by the process 2419060 KB
LOAD stage 2: in use after a collection 1240 KB per session with the one-off costs, budget 2867 KB (reported, not checked)
LOAD stage 2: projected, not measured: 2352 sessions fit with 6500 MB kept free; heap for 2352 sessions: 2223 MB
LOAD stage 3: 300 sessions; resident before collection 2441580 KB, read in 3542 ms
LOAD stage 3: heap used 261345 KB, heap committed 2097152 KB, resident 2442060 KB, JVM native outside the heap 177646 KB, swap 0 KB, available 7482340 KB
LOAD stage 3: per session live heap 814 KB, native 282 KB (of which the JVM tracks -76 KB), together 1096 KB (from stage 1)
LOAD stage 3: in use after a collection 606253 KB, held by the process 2442060 KB
LOAD stage 3: in use after a collection 1174 KB per session with the one-off costs, budget 2867 KB (reported, not checked)
LOAD stage 3: projected, not measured: 2454 sessions fit with 6500 MB kept free; heap for 2454 sessions: 2316 MB
LOAD held 300 of 300 sessions with the rows screen; the ramp did not stop early
LOAD java 25.0.5.1, processors 4, governor unknown, load average 2.58984375
LOAD jvm flags: [-XX:+UseG1GC, -XX:+AlwaysPreTouch, -XX:NativeMemoryTracking=summary, -XX:+ExitOnOutOfMemoryError, --enable-native-access=ALL-UNNAMED, -Xms2g, -Xmx2g, -XX:+UnlockDiagnosticVMOptions, -XX:DisableIntrinsic=_base64_encodeBlock,_base64_decodeBlock]
LOAD allocator: MALLOC_ARENA_MAX=unset, MALLOC_TRIM_THRESHOLD_=unset, MALLOC_MMAP_THRESHOLD_=unset, LD_PRELOAD=unset
LOAD available 7482340 KB, swap in use by this process 0 KB
LOAD machine not idle, times not valid
LOAD SC-011 not checked: the run asked for fewer than 10000 sessions
LOAD not checked by this run: the ten catalog versions (T103), the time to the first screen (SC-005), the frames sent while idle and the memory budget
```

The run with a 256 MB heap, the end of it. Gradle then said `finished with non-zero exit value 1` and `BUILD FAILED`.

```text
LOAD held 200 of 10000 sessions with the rows screen; the ramp stopped for heap
LOAD SC-011 not met on this run for one catalog version; the ten versions come with T103
LOAD not checked by this run: the ten catalog versions (T103), the time to the first screen (SC-005), the frames sent while idle and the memory budget
```

The `empty` run with the default floor. It stopped at 3525 sessions because Gradle daemons held part of the 16 GB and the default floor is 6000 MB.

```text
LOAD held 3525 of 10000 sessions with the empty screen; the ramp stopped for the memory of the machine
LOAD SC-011 not checked: the empty screen has no text of its own session, so a mix-up would not be seen
LOAD not checked by this run: the ten catalog versions (T103), the time to the first screen (SC-005), the frames sent while idle and the memory budget
```

The `empty` run with the lower floor. It took 11 minutes 52 seconds in all.

```text
LOAD stage 1: in use after a collection 334 KB per session with the one-off costs, budget 2867 KB (reported, not checked)
LOAD stage 2: in use after a collection 327 KB per session with the one-off costs, budget 2867 KB (reported, not checked)
LOAD stage 3: in use after a collection 327 KB per session with the one-off costs, budget 2867 KB (reported, not checked)
LOAD stage 4: in use after a collection 329 KB per session with the one-off costs, budget 2867 KB (reported, not checked)
LOAD held 10000 of 10000 sessions with the empty screen; the ramp did not stop early
LOAD SC-011 not checked: the empty screen has no text of its own session, so a mix-up would not be seen
LOAD not checked by this run: the ten catalog versions (T103), the time to the first screen (SC-005), the frames sent while idle and the memory budget
```

## Choices and open questions

- The brief says the tasks `loadTest` and `loadTestArgs` sit in the first commits and must move. They are already in the run commit (`3cac6a05` on the base). `4f265db9` has only the source set and `loadHarnessTest`. Nothing was moved.
- `HeldSession.ended` now skips only sessions the harness closed. It does not also track "the run is over": `LoadRun.run` reads the first problem before it cancels the sessions, and nothing reads `Problems` after that, so such a report has no effect. Should the run close every session before it cancels them, for the reader's sake? Choice taken: no, no test could guard it.
- The full run command in the design has `rate=<rate>`. Slice 1 refuses that argument, so the command in `research.md` leaves it out. Slice 2 should add it.
- "Memory in use per session" in the new line is the growth since the base divided by the sessions held, so it holds the one-off costs, as the example line in the brief says. Choice taken over the total divided by the sessions, which would count the process base.
- The fold keeps `85b3e55` as its own commit, since the brief says to keep what the base has. It could be folded into `1a93cbb` before the pull request. Choice taken: keep it.

## Noticed and not changed

- With the `empty` screen, opening sessions seemed to get slower as more were held. The run to 3525 sessions took 2 minutes and the run to 10000 took 12. No time per stage was measured, and the machine was not idle, so this is only a hint. Slice 2 measures arrivals.

## Skipped

Nothing that needs a device was run. No claim is made about SC-011. The full run is for the owner's laptop.
