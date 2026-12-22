# Run report: 372-measurement-2-bot

All three findings are fixed. No phone or emulator was here, so nothing was run on a device.

Work branch: `crew/372-measurement-2-bot`. Base: `b50e54b3` on `main` at `0704249c`. Last code commit: `85a4884`.

## What I did

- Finding 1: `close()` takes no more frames. The frames already taken go out, each at its time, and then the real connection is closed. A cancel drops them and still closes the real connection.
- Finding 1, outside `DelayedConnection`: `Main.kt` had to change too. Ktor closes the socket when the route handler returns, so the handler now runs in `serveOverDelayedNetwork`, which returns after the late frames are out. The route moved to `Route.sampleSessions` so that a test can run the server wiring.
- Finding 1: a session that fails with an exception also sends what it had sent before it failed. Only a cancel drops frames.
- Finding 2: `VmRSS` is read with the two heaps and once more at the end. `rssPeakMb` is last in the result line and in the table. The reader keeps one file open for the phase and reuses one buffer. A status without `VmRSS` stops the run with an error, so that the figure is never a silent 0. The three readers are passed as `MemoryReaders`.
- Finding 3: at most 16 MiB of frames wait in each direction, in the new class `WaitingBytes`. A larger frame waits alone. The limit of 1,024 frames stays.
- Findings 1 and 3 are folded into the first commit. Finding 2 is folded into the second commit and the script column into the fifth. The first-screen commit had conflicts, solved so that `rssPeakMb` stays last.

## Commits

- `e088394` test(samples): add a delay to the sample server's connection
- `16677d3` test(samples): record the native and process memory peaks in the benchmark app
- `fc0d135` test(samples): time the first screen from the start of the connection
- `88af28d` test(samples): keep the screen on during a benchmark run
- `85a4884` test(samples): pass a network delay on and print the new figures in the matrix

## Commands and exit codes

| Command | Where | Exit |
|---|---|---|
| `./gradlew --init-script samples/server/publish-text-layoutlib.init.gradle.kts :producer-text-layoutlib:publish` | base head | 0 |
| `./gradlew -p samples/server test --tests '*DelayedConnectionTest' --tests '*SampleSessionRouteTest'` | finding 1, new tests, old code | 1 |
| the same | with the fix | 0 |
| `./gradlew -p samples/server test --tests '*DelayedConnectionTest'` | finding 3, new tests, no limit | 1 |
| `./gradlew -p samples/server test` | with the limit | 0 |
| `./gradlew -p samples/app testCurrentBenchUnitTest` | finding 2, stubs | 1 |
| the same | with the code | 0 |
| `./gradlew -p samples/server build` | `e088394`, `16677d3`, `fc0d135`, `88af28d` | 0 |
| `./gradlew -p samples/app check assembleCurrentDebug assembleCurrentBench` | `e088394`, `16677d3`, `fc0d135`, `88af28d` | 0 |
| `./gradlew -p samples/server build --rerun-tasks` | `85a4884` | 0 |
| `./gradlew -p samples/app check assembleCurrentDebug assembleCurrentBench` | `85a4884` | 0 |
| `bash -n samples/scripts/run-update-matrix.sh` | `85a4884` | 0 |
| `python3 .ai/scripts/check-links.py` | `85a4884` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | `85a4884` | 0 |

A first round of the app check ended with exit 1 from the second commit on. detekt asked for raw strings in `ResidentMemoryTest.kt`. That was fixed in the second commit, and the table shows the round after the fix. The three parser breaks were run again on the fixed test.

## Red output

Finding 1, new tests against the old code (`DelayedConnectionTest`, `SampleSessionRouteTest`, exit 1, 11 tests, 3 failed):

- "still waiting when closed, then only what was sent still goes out": `AssertionError at DelayedConnectionTest.kt:103`
- "sent right before close": `AssertionError at DelayedConnectionTest.kt:123`
- "unknown catalog, then it gets the refusal": `ClosedReceiveChannelException`

"a closed connection refuses a message" passed against the old code, as that rule did not change. Four more tests use `serveOverDelayedNetwork` or a cancelled scope. They were written before the code but not run before it, because the function did not exist. Their proof is the breaks below.

Finding 3, against the code with no size limit (exit 1, 21 tests, 5 failed):

- "the real connection fails, then it is refused": line 372
- "a frame above the limit passes alone": line 326
- "the second waits for its turn": line 270
- "only one waits and one is held back": line 290
- "closed, then it is refused and the first frame goes out": line 347

"fill the limit exactly" and "a cancelled waiting send" passed with no limit.

Finding 2, against stubs (exit 1, 36 tests, 5 failed):

- "resident readings that rise and fall": `AssertionError at MemorySamplerTest.kt:99`
- "resident memory highest at the end": `AssertionError at MemorySamplerTest.kt:112`
- "new numbers, when written as a line": `ComparisonFailure at PhaseMeasurementTest.kt:68`
- "a process status, when parsed": `AssertionError at ResidentMemoryTest.kt:23` (before the detekt fix)
- "a status file that changes": `AssertionError at ResidentMemoryTest.kt:53` (before the detekt fix)

"no resident size" passed against the stub.

## Breaks

Each break ended with exit 1 and was undone with the reverse edit.

| Break | Failed test and assertion |
|---|---|
| `close()` closes at once | 6 tests, among them "sent right before close" (line 126) and the refusal test (`ClosedReceiveChannelException`) |
| `close()` still takes frames | 8 tests, "a message is refused" at line 142, others `UncompletedCoroutinesError` |
| no wait when the session fails | "fails after a send", line 157 |
| sender not started at once | "cancelled scope", line 212 |
| sender not tied to the session | "session is cancelled", line 175 |
| closed channel not caught | "closed delegate" and "fails while messages wait", `ClosedSendChannelException` |
| route does not wait | refusal test, `ClosedReceiveChannelException` |
| no limit on the way out | 4 tests, lines 372, 326, 270, 347 |
| no limit on the way in | "one is held back", line 290 |
| exact limit refused | "fill the limit exactly", line 311 |
| large frame never alone | "above the limit" (`UncompletedCoroutinesError`) and "cancelled waiting send" (line 394) |
| waiting senders not freed at the end | "real connection fails", line 372 |
| bytes not given back, on the way out | 3 tests, lines 394, 270 and one `UncompletedCoroutinesError` |
| bytes not given back, on the way in | "one is held back", line 290 |
| cancelled send keeps its bytes | "cancelled waiting send", line 394 |
| parser drops the digits before | "parsed" line 33, "file that changes" line 63 |
| missing size read as 0 | "no resident size", line 45 |
| file not rewound | "file that changes", `IllegalStateException` at line 60 |
| peak is the latest reading | "rise and fall", line 99 |
| no last reading | "highest at the end", line 112 |
| figure not written | "written as a line", `ComparisonFailure` |

## Skipped

- Every step that needs a device. `rssPeakMb` was never read from a phone.
- The full check, as the brief says.

## Noticed and not changed

- `close()` waits as long as the sends take. A peer that stays connected and reads nothing keeps the route handler waiting until the session is cancelled.
- The limit counts waiting frames. The frame that a waiting sender or reader holds comes on top, so one direction can hold 16 MiB and one more frame.
- On the way in, a frame held back by the limit gets its time when it is read, as with the old limit of 1,024 frames.

## Commands for the phone

Run from the repository root, with the device serial in `ANDROID_SERIAL`. `rows-16` comes from the other branch that changes `ProbeScreens.kt`. Without that branch the case shows `died`.

### SC-018, memory and no crash

```sh
RUNS=1 CASES="rows-16 rows-1000" STILL_SECONDS=600 OUT="$PWD/samples/build/sc018-memory" samples/scripts/run-update-matrix.sh
```

Read the `still` table.

- No crash: neither row shows `died`, and the script ends without "did not finish".
- Within 16 MB: take `rows-16` minus `rows-1000` for `rssPeakMb`, the last column, and compare it with 16 MB. It is the peak of the resident memory of the whole process, read every 500 ms.
- To see where the memory is, the limit as one figure is also `rows-16` minus `rows-1000` for `heapPeakMb` plus the same for `nativePeakMb`, compared with 16 MB.
- `totalPssMb` is still one reading of the whole process at the end of the phase, not a peak.
- Never hangs: `frameMax`.
- Shows the newest state it can: `changeP95`.
- Neither of the last two is a full proof.
- One update waiting: not measured here.

### SC-018, update rate

```sh
RUNS=3 CASES="home-100" OUT="$PWD/samples/build/sc018-rate" samples/scripts/run-update-matrix.sh
RUNS=3 CASES="home-100" NETWORK_DELAY_MS=150 OUT="$PWD/samples/build/sc018-rate-delay" samples/scripts/run-update-matrix.sh
```

Read `shown` in the `still` table and divide by 60. Without delay it must be at least 5 per second (`shown` 300 or more). With delay it must be at least 1 per second (`shown` 60 or more). For "never hangs" read `frameMax`, and for "shows the newest state it can" read `changeP95`, both in the `still` table. The script reaches the server over `adb reverse`, so this is not the "local Wi-Fi" of the criterion.

### SC-005

```sh
RUNS=5 CASES="home-1000" SCROLL_SECONDS=5 STILL_SECONDS=10 OUT="$PWD/samples/build/sc005" samples/scripts/run-update-matrix.sh
```

`firstScreenMs` must be under 1000. It starts when the app first asks for a connection and ends when the first ticker is drawn. "Accepted" falls inside that time and has no figure of its own. It does not include process start, and the frame reaches the glass a little after the draw. The first run also meets a cold server. This is over `adb reverse` too.

## Open questions

- `Main.kt` is not named in finding 1. Choice: change it, because the fix does not work without it.
