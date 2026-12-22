# Run report: 372-measurement-2

The four items are done. No phone or emulator was here, so nothing was run on a device.

Work branch: `test/372/slow-network-and-peaks`. Base: `32636dd5`. Last code commit: `7920451`.

## Commits

- `795176c` test(samples): add a delay to the sample server's connection
- `736b7a0` test(samples): record the native and process memory peaks in the benchmark app
- `ee2e92e` test(samples): time the first screen from the start of the connection
- `b0127c6` test(samples): keep the screen on during a benchmark run
- `7920451` test(samples): pass a network delay on and print the new figures in the matrix

## What changed

- `SSRCOMPOSE_SAMPLE_DELAY_MS` wraps each screen connection in `DelayedConnection`. The `/clock` route is not delayed. Each direction holds at most 1,024 waiting frames, then the writer waits.
- The result line has three new figures at the end: `nativePeakMb`, `totalPssMb` and `firstScreenMs`. `firstScreenMs` is measured once per run and written on both phase lines.
- The native heap is read with the Java heap, and once more at the end of the phase. The Java heap readings are as before. `totalPssMb` is one reading at the end of the phase, not a peak.
- `HeapSampler.kt` is now `MemorySampler.kt`, and its test moved with it.
- The benchmark activity keeps the screen on. Without this the screen timeout could stop a 10 minute phase. I found no other limit that stops it earlier. The script's wait limit grows with `STILL_SECONDS`.
- The script takes `NETWORK_DELAY_MS`. The new columns are last. The note after `serverCpuMs/shown` moved from the heading to a line under the tables, so that the columns after it line up.

## Commands and exit codes

On the untouched base:

| Command | Exit |
|---|---|
| `./gradlew --init-script samples/server/publish-text-layoutlib.init.gradle.kts :producer-text-layoutlib:publish` | 0 |
| `./gradlew -p samples/server build` | 0 |
| `./gradlew -p samples/app check assembleCurrentDebug assembleCurrentBench` | 0 |

On the last code commit:

| Command | Exit |
|---|---|
| `./gradlew -p samples/app check assembleCurrentDebug assembleCurrentBench` | 0 |
| `./gradlew -p samples/server build` | 0 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |
| `bash -n samples/scripts/run-update-matrix.sh` | 0 |
| `shellcheck samples/scripts/run-update-matrix.sh` (0.9.0, installed for this run) | 1 |

The one `shellcheck` message is SC2015 (info) on the `kill` line of `cleanup`. That line was there before.

I also ran the script's `print_table` alone on made-up result files. Both tables lined up, and a missing case showed `died`. The whole script was not run, since it needs a device.

## The server with and without the delay

The built server, from `./gradlew -p samples/server installDist`, was started with and without `SSRCOMPOSE_SAMPLE_DELAY_MS=150`. A temporary JVM client, not committed, sent the introduction and then asked for `rows-0`. Each run used a new socket.

| Run | Accepted, no delay | Accepted, 150 ms | First screen reply, no delay | First screen reply, 150 ms |
|---|---|---|---|---|
| first (cold server) | 159 ms | 472 ms | 916 ms | 1170 ms |
| second | 7 ms | 312 ms | 177 ms | 525 ms |
| third | 3 ms | 313 ms | 134 ms | 436 ms |

A warm round trip is about 305 ms longer, which is 150 ms each way. With `SSRCOMPOSE_SAMPLE_DELAY_MS=-1` the server exits with 1 and `SSRCOMPOSE_SAMPLE_DELAY_MS must be a whole number of milliseconds, 0 or more`.

## Red output and breaks

Every break was undone, and the tests passed again.

### Delay (`DelayedConnectionTest`)

Against a stub that returned the connection unchanged, 6 tests ran and 5 failed with `AssertionError`: two sent together, sent later, slow first send, from the other side, and still waiting when closed. The no-delay test passed against the stub. After the code was written, one test still failed with `UncompletedCoroutinesError` because the test did not close its connection. I fixed the test.

| Break | Failed assertion |
|---|---|
| delay inside `send` | two together: expected `[(1,150),(2,150)]`, was `[(1,150),(2,300)]`; sent later: `(2,400)` for `(2,250)`; slow first send and still waiting also failed |
| one coroutine per message | slow first send: expected `[(1,200),(2,200)]`, was `[(2,150),(1,200)]`; still waiting: `ClosedSendChannelException` |
| incoming stamped after the wait before it | from the other side: was `[(1,150),(2,300),(3,450)]` |
| close lets waiting frames go out | still waiting: expected `[]`, was `[(1,150),(2,150)]` |
| wrapper added for zero | no delay: expected the same instance, was `DelayedConnection` |

The order break is only seen with a slow write. On the test clock, equal delays keep their order without one. No break of the incoming side reorders frames.

### Setting (`SampleNetworkDelayTest`)

Against a stub that returned zero: a good value `expected <150ms> but was <0s>`; a wrong value `Delay '-1' should be rejected`.

| Break | Failed assertion |
|---|---|
| value ignored | `expected <150ms> but was <0s>` |
| wrong value accepted | `Delay '-1' should be rejected` |
| default of 1 ms | `expected <0s> but was <1ms>` |

### Memory (`MemorySamplerTest`, `PhaseMeasurementTest`)

Against a stub that read no native memory: `expected MemoryPeaks(3, 30) but was MemoryPeaks(3, 0)` and `expected <40> but was <0>`. Report line: `expected ...bytesReceived=900[ nativePeakMb=3.0 totalPssMb=4.0] but was ...bytesReceived=900[]`.

| Break | Failed assertion |
|---|---|
| native: last reading, not highest | was `MemoryPeaks(3, 20)` |
| heap: last reading, not highest | `expected <30> but was <20>` |
| no native reading at the end | `expected <40> but was <30>` |
| sampler not joined | `expected <5> but was <0>` |
| native column shows the total | `nativePeakMb=[3].0` was `[4].0` |
| an old column removed (`gcCount`) | the line comparison failed at `gcCount=0` |

### First screen (`FirstScreenTimerTest`, `PhaseMeasurementTest`)

Against a stub that returned 0: both timer tests `expected <250.0> but was <0.0>`, and the report line lacked `firstScreenMs=250.0`.

| Break | Failed assertion |
|---|---|
| last connect counts | `expected <250.0> but was <-550.0>` |
| last draw counts | `expected <250.0> but was <900.0>` |
| wrong unit | `expected <250.0> but was <125.0>` |
| figure left out of the line | the line lacked `firstScreenMs=250.0` |

Keep screen on and the script have no tests. The first needs a device.

## Tests that hold "one update waits"

Server, under `producer/src/test/kotlin/dev/tonholo/ssrcompose/producer/`:

- `internal/measuring/SendWindowTest.kt:27`, `:39`, `:52`
- `internal/LiveScreenWindowTest.kt:59`, `:83`, `:110`
- `internal/session/ProducerSessionWindowTest.kt:28`, `:46`, `:70`

Consumer, under `consumer/src/commonTest/kotlin/dev/tonholo/ssrcompose/consumer/internal/session/`. These hold that the app acknowledges a frame only once it is done with it:

- `ConsumerSessionAcknowledgementTest.kt:26`, `:54`, `:73`, `:94`

I read their names and did not run them, since library code did not change.

## Commands for the phone

Run from the repository root, with the device serial in `ANDROID_SERIAL`. `rows-16` comes from the other branch that changes `ProbeScreens.kt`. Without that branch the case shows `died`.

### SC-018, memory and no crash

```sh
RUNS=1 CASES="rows-16 rows-1000" STILL_SECONDS=600 OUT="$PWD/samples/build/sc018-memory" samples/scripts/run-update-matrix.sh
```

Read the `still` table.

- No crash: neither row shows `died`, and the script ends without "did not finish".
- Within 16 MB: `rows-16` minus `rows-1000`, for `heapPeakMb` and `nativePeakMb`. `totalPssMb` is a check on the whole process at the end of the phase.
- One update waiting: not measured here.

### SC-018, update rate

```sh
RUNS=3 CASES="home-100" OUT="$PWD/samples/build/sc018-rate" samples/scripts/run-update-matrix.sh
RUNS=3 CASES="home-100" NETWORK_DELAY_MS=150 OUT="$PWD/samples/build/sc018-rate-delay" samples/scripts/run-update-matrix.sh
```

Read `shown` in the `still` table and divide by 60. Without delay it must be at least 5 per second (`shown` 300 or more). With delay it must be at least 1 per second (`shown` 60 or more). The script reaches the server over `adb reverse`, so this is not the "local Wi-Fi" of the criterion.

### SC-005

```sh
RUNS=5 CASES="home-1000" SCROLL_SECONDS=5 STILL_SECONDS=10 OUT="$PWD/samples/build/sc005" samples/scripts/run-update-matrix.sh
```

`firstScreenMs` must be under 1000. It starts when the app first asks for a connection and ends when the first ticker is drawn. "Accepted" falls inside that time and has no figure of its own. It does not include process start, and the frame reaches the glass a little after the draw. The first run also meets a cold server. This is over `adb reverse` too.

## Noticed and not changed

- With a delay, the last message before a close is lost. The producer closes right after it sends a refusal, and closing drops waiting frames, as the brief asks. A client with a wrong contract version saw a normal close and no reason. This does not touch an accepted session.
- The harness keeps one record per frame and per tick seen. In a 10 minute phase at 16 ms this is likely a few MB of Java heap more than at 1 second. That is an estimate. It counts against the 16 MB.
- The server clock offset is estimated once, before the still phase. Over 10 minutes clock drift can move `changeP50` and `changeP95`.

## Skipped

- Every step that needs a device.
- The full library check, as the brief says.

## Open questions

- Should a delayed close still deliver what was sent before it? I kept "close drops what waits", as the brief says.
- Should the harness's own records be kept out of the memory peak before SC-018 is judged? I did not change them.
- Is USB with an added delay enough for the "local Wi-Fi" parts? I added no Wi-Fi path, since the radio test is out of scope.
