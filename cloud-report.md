# Run report: 372-measurement-2-repair

Both findings are fixed. No phone or emulator was here, so nothing was run on a device.

Work branch: `test/372/slow-network-and-peaks`. Base: `32636dd5`. Last code commit: `d34a453`.

## What I did

- `DelayedConnection.sendWhenDue` now calls `close()` in a `finally`, so the connection closes however the loop ends. The catch of `ClosedSendChannelException` stays, now empty, so that a closed delegate still does not fail the session.
- Two tests in `DelayedConnectionTest`, one for a delegate whose `send` throws `ClosedSendChannelException` and one for `CancellationException`. Each asserts that `incoming` ends and that the delegate was closed.
- The change is folded into the first commit, and the branch was pushed with `--force-with-lease`.

## Commits

- `d5fcd55` test(samples): add a delay to the sample server's connection
- `377ccce` test(samples): record the native and process memory peaks in the benchmark app
- `ee7cb69` test(samples): time the first screen from the start of the connection
- `1019df3` test(samples): keep the screen on during a benchmark run
- `d34a453` test(samples): pass a network delay on and print the new figures in the matrix

`git diff 79204510 d34a453` shows only `DelayedConnection.kt` and its test.

## Commands and exit codes

| Command | Where | Exit |
|---|---|---|
| `./gradlew --init-script samples/server/publish-text-layoutlib.init.gradle.kts :producer-text-layoutlib:publish` | base head | 0 |
| `./gradlew -p samples/server test --tests '*DelayedConnectionTest'` | new tests, old code | 1 |
| the same | with the fix | 0 |
| the same | closing taken away | 1 |
| `./gradlew -p samples/server build` | with the fix, before the commit | 0 |
| `./gradlew -p samples/server build` | `d5fcd55`, outputs reused | 0 |
| `./gradlew -p samples/server build --rerun-tasks` | `d34a453` | 0 |
| `python3 .ai/scripts/check-links.py` | `d34a453` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | `d34a453` | 0 |

The other three commits were not built one by one. Their server sources are the same as in `d5fcd55`, and their other files are the same as before the rebase.

## Red output and break

Against the old code, only the cancel test failed: `java.lang.AssertionError at DelayedConnectionTest.kt:138`, which is `assertTrue(received.isCompleted)`. The closed delegate test passed, because the old code already closed in that case.

With the `close()` removed from the `finally`, 8 tests ran and 2 failed, then the line was restored:

- closed delegate: `AssertionError at DelayedConnectionTest.kt:121`, `assertTrue(received.isCompleted)`
- cancelled send: `AssertionError at DelayedConnectionTest.kt:138`, the same assertion

## Skipped

- Every step that needs a device.
- The sample app and the full check, as the brief says.
- The skill `rafaeltonholo-skills:kotlin-coroutines-guidance` is not on this machine. I used the coroutine rules of the common file.

## Commands for the phone

Run from the repository root, with the device serial in `ANDROID_SERIAL`. `rows-16` comes from the other branch that changes `ProbeScreens.kt`. Without that branch the case shows `died`.

### SC-018, memory and no crash

```sh
RUNS=1 CASES="rows-16 rows-1000" STILL_SECONDS=600 OUT="$PWD/samples/build/sc018-memory" samples/scripts/run-update-matrix.sh
```

Read the `still` table.

- No crash: neither row shows `died`, and the script ends without "did not finish".
- Within 16 MB: the limit is one figure. Take `rows-16` minus `rows-1000` for `heapPeakMb` and for `nativePeakMb`, add the two differences, and compare the sum with 16 MB.
- Also compare `rows-16` minus `rows-1000` for `totalPssMb` with 16 MB. It is one reading of the whole process at the end of the phase, not a peak.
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

## Noticed and not changed

- A send that fails with another exception, such as `IOException`, now closes the connection too. The failure still stays in the sender, as the review described.

## Open questions

None.
