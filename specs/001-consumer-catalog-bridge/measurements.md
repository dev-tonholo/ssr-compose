# Update pipeline measurements

This file holds the experiment details for the as-shipped check of #444. The compact outcome, and what is still open, is in [research.md](research.md#as-shipped-benchmark-t145-open). The raw files are in the ignored `.crew/` folder and are listed at the end.

## Revisions and set-up

| Item | Value |
|---|---|
| Candidate | `447fcbaea85c70fd30d8916fcec309a2448d8ca8` (branch `perf/444/child-drawing`) |
| Main | `6a9c01d3628df9e9876a08bf02cb615314f74ea5` |
| #340 | Not in either side. Its commit `95af9eb7` is an ancestor of neither revision |
| Build type | Bench APKs from `assembleCurrentBench`, with the tracer patch for the traced ones. The spec's reference is a release build (`spec.md`, line 378). The report does not show a release build, so this is not verified |
| Moto G6 | Serial `0048569855`, Android 9 (API 28), the performance gate |
| Pixel 7 Pro | Serial `2B071FDH300D7A`, Android 17 (SDK 37), used for the device test classes and the light-mode visual check |
| Phone state, G6 | Battery 100 percent, 21 to 27 C, about 16 GB free, TalkBack off |
| Night mode | On for every G6 capture. Off on the Pixel |
| Tools | adb 37.0.3, android CLI 1.1.17205650, Python 3.15.1, Perfetto trace processor 55.3, bash 3.2.57 |

APK SHA-256 values, from `.crew/qa-444-device/apk/SHA256.txt` and the capture logs:

| APK | SHA-256 | Used for |
|---|---|---|
| base-traced | `2ddc6b490a6757924d68ca650ad6d3e84ea8990dbc1e5fc1484ba72dba78913a` | Scored main captures (trace callback off), G6 visual check |
| head-traced | `68e4ab0a472809fb9b32e30b9552af2162ec334833d56ff8645ca5bb7eec49eb` | Scored head captures (trace callback off), held check, G6 visual check |
| base-plain | `d18830a442ccbd3f2223d447a712089c00587310022db1bda12a3f7905e1bbc0` | Update matrix, Pixel light check |
| head-plain | `0e121a0d0126693777ea768d8d3b32db17bd5d328de726fd043010d1d909d4cf` | Update matrix, Pixel light check |

The tracer patch has SHA-256 `effaf6733e48b9c43398fb53fa21e31ab0a0661869dcc26bfecd1639d79af6ba`. The init script has SHA-256 `28df29bf11ceca120ccf4e3e8ee1e08c0b4bccf66f54c3344d555c75fe0efac8`.

Server builds: the matrix built the sample server once per side, which the brief did not ask for. The two installed distributions match: 112 files on each side, all byte-identical, covering the jars (so the resolved dependencies) and the launch scripts. Both matrix server logs show the same layoutlib font paths and no errors. The JDK was not recorded in the matrix logs. The light follow-up saw one `JAVA_HOME` in its own session, which does not show that the matrix runs used the same JDK, so the JDK match is unverified. The report does not say which server build the scored G6 captures used, so that is unverified too.

## Trace-only and matrix metrics

These two kinds of numbers measure different things. Do not compare one with the other.

| Metric | Source | Build | Where |
|---|---|---|---|
| GC-free update median (10.7 and 357.1 ms) | Perfetto trace, one update = its largest frame | Traced APK, trace callback off | Scored captures |
| Child body counts per update | Perfetto trace, section names | Traced APK, trace callback on | Traced captures, held check |
| frameP50, frameP95, changeP50, changeP95 | The app's own recorder, median of 3 runs | Plain APK | Update matrix |

The scored G6 numbers and the matrix changeP50 both describe an update, but they start and stop at different points. The matrix changeP50 on `rows-1000` is 403.9 ms on the candidate, while the scored GC-free median is 10.7 ms. Both are true. The scored median leaves out updates with GC and counts only the update's largest frame.

## Scored timing, `rows-1000`, Moto G6

Order: main, head, head, main, main, head, head, main. That is ABBA twice (A is main, B is head), with the captures named `b1` to `b8` in `.crew/qa-444-device/scored-r2/`.

| Capture | Side | GC-free updates (ms) |
|---|---|---|
| b1 | main | 366.0 |
| b2 | head | 10.5, 10.9, 10.7 |
| b3 | head | 10.4, 10.8, 12.0 |
| b4 | main | 361.0, 356.2 |
| b5 | main | 363.3, 357.7, 357.1 |
| b6 | head | 11.6, 10.7, 10.6 |
| b7 | head | 10.7, 10.6, 10.8 |
| b8 | main | 351.2, 349.6, 348.8 |

Results, from `.crew/qa-444-device/evidence/timing-main.txt` and `timing-head.txt`:

| Side | GC-free updates (n) | Median (ms) | Gate | Result |
|---|---|---|---|---|
| Main | 9 | 357.1 | Control 320.4 to 391.6 (356.0 plus or minus 10 percent) | Pass |
| Head | 12 | 10.7 | At most 21.3 (19.4 plus 10 percent) | Pass |

Excluded updates:

| Side | GC | Single-frame | Truncated | Total updates seen |
|---|---|---|---|---|
| Main | 13 | 2 | 2 | 26 |
| Head | 12 | 1 | 0 | 25 |

GC-free rule, as the analyzer applies it (`.crew/qa-444-prep/scripts/analyze_updates.py`, header and `gc_ns`): an update's time is its largest frame. GC is the time `HeapTaskDaemon` threads spend running inside that largest frame. An update whose GC time is 1 ms or more is left out as a GC update. Truncated updates (cut at a trace edge) are left out. Single-frame updates are left out unless the run passes `--allow-single-frame`. Nothing is dropped for being short: there is no 10 ms floor, and no pooled update was 10 ms or less on either side. Running with `--allow-single-frame` leaves both medians the same, because all three single-frame updates had GC.

Sensitivity checks:

- Without `b1`, the main control is 356.7 ms (n=8). It still passes.
- `b1` was the noisiest capture. Its busiest other threads were `ptz-rcs-2` (3.5 s of 6.2 s) and `kswapd0` (3.3 s, memory reclaim). The trace does not name the process behind `ptz-rcs-2`.
- The main GC updates ran about 455 to 750 ms each.

Load caveats:

- The Play Store (`com.android.vending`) background thread used 0.00 cores in all eight captures. Other phone threads used 0.58 to 0.60 cores, except `b1` at 2.05.
- The Mac had a 1-minute load average of about 3.9 to 8.2 during the captures. Finder used about one core throughout.
- Logs for each capture carry battery, temperature, storage, top processes and accessibility state.
- Night mode was on for every G6 capture. Accessibility was off for the scored captures and the matrix settles. It was on during the held and visual runs, because the `android` helper turned it on.

Earlier attempts, kept and not used for scoring:

| Folder | What happened |
|---|---|
| `.crew/qa-444-device/scored-aborted-sigpipe/` | The capture script stopped before launch. No data |
| `.crew/qa-444-device/scored-contaminated-overlap/` | `adb install` hung behind a Play Protect check, and four captures overlapped. Invalid |
| `.crew/qa-444-device/scored/` (u1 to u4) | Main control invalid: n=4, median 501.3 ms, with the Play Store busy (bgExecutor 0.89 to 1.84 cores). The head traces in this set also ran with the Play Store busy. See `.crew/qa-444-device/DIVERGENCE.md` |
| `traced/t-head-nodes`, `traced/t-base-nodes` | The sample server exited with code 0 during the first attempt, cause unknown. Retries are `t2` and `t3`. Unscored |

Script fixes made during the work, recorded as caveats:

- The capture script's install and check code used `[[ ]]` under `set -e`. On bash 3.2, a failing `[[ ]]` does not stop the script, so the hash, still-phase and accessibility checks could not stop a run. A hand check of all eight logs found no failure, and the script is fixed now.
- The capture script now takes a device lock, gives up an install after 90 seconds, skips reinstalling the same APK (so an ABBA run needs three installs, not four), refuses to run behind a Play Protect dialog, checks that the app is in front, and records phone load before and after.
- The matrix copy used for the run changes two things, on both sides in the same way (`.crew/qa-444-device/evidence/matrix-script-base.diff` and `matrix-script-head.diff`). The install goes through `matrix-install.sh`, which handles the approved Play Protect prompt. `settle.sh` waits 150 seconds after each install. The run took longer than the planned 60 minutes.
- One Play Protect prompt for the sample app was declined, as the owner approved. None was accepted.

## Body counts per complete update, traced

Counts from `.crew/qa-444-device/evidence/counts-*.txt`. A complete update is counted whether or not it had GC.

Drawn-only means the drawing section that runs once per child: `DrawnNode.<anonymous>` (line 43) on main, and `DrawnChildren.Draw` (line 86) on head. The total counts every section listed in `counts-*.txt`.

| Section | Main rows | Main nodes | Head rows | Head nodes |
|---|---|---|---|---|
| Drawn-only (per child) | 2002 | 5051 | 2 | 2 |
| All sections counted | 2020 | 5069 | 20 | 20 |

Source traces: main rows from `traced/t-base-rows`, main nodes from `traced/t3-base-nodes` (two complete updates, both with GC, so that trace has no GC-free update). Head from `traced/t-head-rows` and `traced/t2-head-nodes`.

The head counts do not grow from rows to nodes. The head path runs only the changed ticker, which is what the spec asks for.

Head update time still grows with document size. The matrix shows this: the head still-phase frameP95 is 103.3 ms on rows and 153.3 ms on nodes. Its scroll-phase changeP50 is 422.1 ms against 866.6 ms. The traced times (13.4 ms rows, 27.4 ms nodes) are not scored, because they were taken right after installs with the Play Store busy.

## Update matrix

Unpatched plain APKs, one side at a time. Three runs per case, so nine runs per side. Each cell is the median of three runs, from `.crew/qa-444-device/logs/matrix-r1-base.log` and `matrix-r1-head.log`. The relative change is (head minus main) divided by main, computed here from the raw table.

| Phase | Case | frameP95 main to head (ms) | Change | changeP50 main to head (ms) | Change |
|---|---|---|---|---|---|
| Still | home-1000 | 23.9 to 23.6 | -1.3% | 67.4 to 67.3 | -0.1% |
| Still | rows-1000 | 567.6 to 103.3 | -81.8% | 773.0 to 403.9 | -47.8% |
| Still | nodes-1000 | 2384.7 to 153.3 | -93.6% | 3467.1 to 810.9 | -76.6% |
| Scroll | home-1000 | 23.4 to 23.7 | +1.3% | 62.9 to 64.3 | +2.2% |
| Scroll | rows-1000 | 537.4 to 62.0 | -88.5% | 841.3 to 422.1 | -49.8% |
| Scroll | nodes-1000 | 2409.2 to 140.7 | -94.2% | 3735.8 to 866.6 | -76.8% |

Worst observed relative change: +2.2%, changeP50 on `home-1000` while scrolling. The limit is 10 percent, so this passes. No reverse-order round was needed.

Load and recording caveats: the matrix ran one side at a time. The Mac's 1-minute load was read once per side, after the install: 2.73 for main and 2.52 for head. The matrix logs do not record `RUNS` or `CASES`. The nine runs per side appear as the files `<case>-r1` to `<case>-r3` for each of the three cases.

The `home-1000` case is the screen with the `ExpandablePanel` slot. It does not cover a large slot.

## Held scroll, `rows-1000`, head only

Main was not run for this check, because the brief did not ask for it.

- Ticker at the top before the scroll: `1797703726591`.
- Scrolled to row 500. Row 500's bounds were `[48,1423][393,1480]` before the held phase and the same after it. Rows 499 and 501 were also unchanged.
- The held phase lasted 60 seconds with no swipes. It received 60 updates, and the top ticker was drawn zero times.
- `held/held.atrace` shows six updates in that window. Each ran the ticker path, with 20 bodies, and no other row path.
- Ticker at the top after scrolling back up: `1797704428432`, newer than before.

The scroll offset stayed the same across the updates, so the offset did not move.

## Visual parity

Night mode on, Moto G6. `rows-1000` (the eight scored captures), `rows-panel-0`, and `home-1000` with the panel closed and open. Main and head match except for the ticker and the clock. The sample app still draws a light window, so this run does not check a dark theme. The consumer error screen does follow dark (`traced/t-head-nodes.png`).

Night mode off, Pixel 7 Pro. Night mode read `no` before and after each run. `rows-1000`, `rows-panel-0` and `home-1000` with the panel open and settled match, except for the clock and the ticker.

A short gap in the first Pixel `home-1000` capture:

- The first pair, taken about 5 seconds after the tap, did not match. On main, the ticker and footer sat about one text line lower.
- The same gap showed on the candidate at 5 seconds, in one of the repeat runs.
- Across three opens per side, the gap showed in one of three main opens and one of three candidate opens. It was gone at 15 and 30 seconds in every repeat.
- Main has the gap too, so #444 did not introduce it. Three opens per side cannot show whether #444 changed how often it happens or how long it lasts. This is a shared observation only. No rate or duration equivalence is claimed. The cause was not looked for, and it may be worth a separate item.

Files: `.crew/qa-444-device/light-follow-up/REPORT.md`, `base-*.png`, `head-*.png`, `panel/`, `bounds.txt`.

### Paired dark-theme check

On 2026-12-19, the Moto G6 (Android 9, API 28) ran `6a9c01d3` and
`447fcbae` with the same QA-only dark patch and one sample server for both.
The patched fixture drew a `#303030` background with `#EDEDED` text
and text field border. The QA builds used the same palette, spacing and
layout inputs. The patch stayed out of the shipping sample.

| View | Result | Capture pair in `shots/` |
|---|---|---|
| `rows-1000`, scrolled | Same 55 texts and element sizes. The 4 px vertical offset fell within repeated swipe variation. | `{base,head}-rows-1000-scrolled.png` |
| `rows-panel-0`, scrolled | Same 17 texts and element sizes. The 3 px vertical offset also fell within repeated swipe variation. | `{base,head}-rows-panel-0-scrolled.png` |
| `home-1000`, open slot | Both opened the panel. The server text was legible and the settled element bounds matched. The ticker digits differed. | `{base,head}-home-open-30s.png` |

Both sides showed a one-line gap at about 5 seconds after opening the
panel and had settled by 15 seconds. There was one open per side, so the
frequency of the gap remains unknown. The top-of-list screenshots matched
except for the ticker. The base layout dump for that view captured only the
system bars, so its element bounds were unavailable.

Dark visual parity passed for the three tested views. Release performance
remains open under T145. The raw report, exact patch, build logs and
screenshot pairs are in the local crew archive at
`.crew/archives/spec-0001-2026-12-19/perf-444-child-drawing/dark-follow-up/`.

## Device test classes, Pixel 7 Pro

Command, head:

```sh
ANDROID_SERIAL=2B071FDH300D7A ./gradlew :consumer:connectedAndroidDeviceTest -Pandroid.testInstrumentationRunnerArguments.class=dev.tonholo.ssrcompose.consumer.internal.document.ScrollAccessibilityTest,dev.tonholo.ssrcompose.consumer.internal.document.DrawnDocumentPlacementTest,dev.tonholo.ssrcompose.consumer.internal.document.DocumentScrollTest,dev.tonholo.ssrcompose.consumer.internal.document.SlotLocalsProbeTest
```

Per class, from the XML result files:

| Class | Tests | Head run 1 | Head run 2 | Main run |
|---|---|---|---|---|
| ScrollAccessibilityTest | 5 | 4 pass, 1 fail | 4 pass, 1 fail | 4 pass, 1 fail |
| DrawnDocumentPlacementTest | 3 | 3 pass | 3 pass | 3 pass |
| DocumentScrollTest | 1 | 1 pass | 1 pass | 1 pass |
| SlotLocalsProbeTest | 1 | 1 pass | 1 pass | 1 pass |

The one failure is the same on both revisions: `given_a_thousand_rows__when_scrolled_to_the_end__then_a_service_gets_only_the_rows_on_screen`. Expected `[Row 995 ... Row 999]`, actual `[Row 994 ... Row 999]`. The service sees one extra row at the end of the list. The failure is on main too, so it is not caused by #444. It is tracked in #451 (open, "Investigate extra accessibility row at the end of a list on Pixel 7 Pro").

The head functional report (`.crew/qa-444-functional/REPORT.md`) says the base had not been checked. The base XML now answers that. The base result is 9 of 10 with the same failure.

Raw files:

- Head: `.crew/qa-444-functional/run1-pixel7pro/TEST-Pixel 7 Pro - 17.xml` and `run2-pixel7pro/`, with logs `pixel7pro-connected.log` and `pixel7pro-connected-rerun.log`.
- Main: `.crew/qa-444-functional/run-base-6a9c01d3/TEST-Pixel 7 Pro - 17.xml`, with log `base-connected.log` (`BUILD FAILED`, with failing tests). The main run was made from `.crew/qa-444-functional/base-6a9c01d3/`.

Not run: an emulator, the full consumer device suite, and the Moto G5. The four classes above are the only instrumented tests run. This does not show a clean device suite.

## Replay the recorded traces

The local crew archive at
`.crew/archives/spec-0001-2026-12-19/perf-444-child-drawing/trace-replay/`
contains the original traces, the analyzer, capture scripts and logs. It is
stored separately from the Git checkout. Keep the archived `qa-444-device/`
and `qa-444-prep/` folders next to each other. Use Python 3 and Perfetto's
`trace_processor_shell` at `~/.local/share/perfetto/prebuilts/`. Run the
following Python commands from the archived `qa-444-device/` directory.
The original shell recipe and its outputs are in `evidence.sh` and `evidence/`.

```sh
python3 -I ../qa-444-prep/scripts/analyze_updates.py scored-r2/b1-base.atrace scored-r2/b4-base.atrace scored-r2/b5-base.atrace scored-r2/b8-base.atrace --min-updates 6 --control-ms 356.0
```

```sh
python3 -I ../qa-444-prep/scripts/analyze_updates.py scored-r2/b2-head.atrace scored-r2/b3-head.atrace scored-r2/b6-head.atrace scored-r2/b7-head.atrace --min-updates 6 --max-median-ms 21.3
```

Body counts, traced (the held check used the same tool with body prefixes):

```sh
python3 -I ../qa-444-prep/scripts/analyze_updates.py held/held.atrace --body-prefix consumer.internal.document. --body-prefix samples.app. --body-prefix consumer.internal.measure.MeasuredComponent
```

The scored traces in the archive came from `capture.sh`, run once per leg
in the ABBA order above (main, head, head, main, main, head, head, main).
The original script uses the QA worktree's paths. The archived `build-all.sh`
and the capture logs identify the APKs and device setup.

```sh
bash .crew/qa-444-device/capture.sh <label> <base|head> rows-1000 false .crew/qa-444-device/scored-r2
```

## Run the update matrix again

On the Moto G6, run this from each of the two pinned checkouts, one side at
a time. Keep the output from each checkout.

```sh
ANDROID_SERIAL=0048569855 CASES="home-1000 rows-1000 nodes-1000" RUNS=3 bash samples/scripts/run-update-matrix.sh
```

The recorded run used copies of this script with a 150-second wait after
install and an install helper for the Play Protect prompt. The script
diffs and matrix results are in the trace replay archive.

## Other QA commands

Server comparison, run from `.crew/qa-444-device/light-follow-up`. Output is in `compare_servers.txt`:

```sh
python3 -I compare_servers.py
```

Device test classes: the Pixel command above.

## Raw QA files

All these paths are in the ignored `.crew/` folder. Large binaries are not committed.

- Review, round two: `.crew/review-444/r2/REVIEW.md`
- Design validation: `.crew/validate-444.md`
- Moto G6 QA report: `.crew/qa-444-device/REPORT.md`
- Divergence log: `.crew/qa-444-device/DIVERGENCE.md`
- Scored, held and traced captures: `.crew/qa-444-device/scored-r2/`, `held/`, `traced/`, with logs and `.result` files
- Matrix output: `.crew/qa-444-device/matrix-r1-base/`, `matrix-r1-head/`, console `logs/matrix-r1-base.log` and `logs/matrix-r1-head.log`
- Analyzer output per command: `.crew/qa-444-device/evidence/`
- Pixel light and visual follow-up: `.crew/qa-444-device/light-follow-up/REPORT.md`
- Pixel functional report: `.crew/qa-444-functional/REPORT.md`, with the XML files named above

## SC-020 release checkpoint, Moto G6

On December 20, 2026 UTC, the Moto G6 (Android 9, API 28, 60 Hz) ran
`rows-1000` from main `683103dd2eb2d71dda4dc09155c0a7ba9a1a0b0b`, with
one row changing each second. QA built `currentRelease` with a local
timing patch, verified the signed APKs were non-debuggable, speed-compiled
them on the device, and connected over loopback TLS.

The timing window starts at decoding the received frame and sums that
work with all reconciliation attempts for the revision. It leaves out
initial documents, transport, dispatcher hops, waiting for the previous
revision, and display work. After 5 seconds of warmup, each leg measured
60 seconds of steady-state updates. Full JSON frames were 354,341 to
356,345 bytes. Every timed update ran off the main thread.

| Capture | Updates | Min (ms) | Median (ms) | P95 (ms) | P99 (ms) | Max (ms) | Over 50 ms |
|---|---:|---:|---:|---:|---:|---:|---:|
| Recorder only, two legs | 117 | 223.086 | 246.496 | 291.113 | 296.782 | 352.655 | 117 |
| Recorder and atrace, three legs | 179 | 228.659 | 255.033 | 302.070 | 306.824 | 310.211 | 179 |
| Traced legs, GC-free | 133 | 228.659 | 251.359 | 263.070 | 265.829 | 266.140 | 133 |
| Traced legs, GC overlap | 46 | 245.350 | 293.063 | 305.042 | 310.211 | 310.211 | 46 |

SC-020 failed its 50 ms limit. Recorder-only medians were 225.717 ms for
decode and 20.571 ms for reconciliation. No scored update retried the
reconciliation or recorded work on the main thread. The traced legs'
pooled median was 8.537 ms higher. Host load rose during the second
recorder-only leg. Its median was 246.496 ms, within 0.04 ms of the first.

Android 9 did not emit application trace sections for this release build.
The analysis used recorder timestamps and compared them against Perfetto
scheduling and GC intervals. The zero-offset scheduling peak came from a
heuristic scan over `Default*` workers (it did not join on OS thread ID).
The raw SC-020 timing failure holds independently without GC classification;
a positive GC-split pass would require verified OS-thread alignment.
The measurement shows the cost of full-frame decoding on this workload.
T145 remains open, and the spec's SC-017 and SC-019 conditions for
ScreenPatch remain in force.

The local archive at
`.crew/archives/spec-0001-2026-12-20/sc020-release-checkpoint/`
contains the build and run commands, APK and patch checksums, report,
per-revision TSVs, traces, GC splits, and analysis scripts.

Download the [SC-020 source-only replay fixture](fixtures/ssr-compose-sc020-replay-683103dd.zip)
and follow its `README.md`. The ZIP contains the exact source patches,
the plain activity overlay, and portable helpers. Its SHA-256 is
`ab9db1f743f6b9d7de762512726e01b3ba5fe56b379db391716dc33035797765`.

### Checkpoint commands

Use an isolated checkout at `683103dd`. This run added three local
patches: a loopback TLS listener for the sample server, timing inside the
consumer's decode and reconcile blocks, and a release overlay with
`Sc020Activity` and trust limited to the temporary loopback CA. Use the
replay fixture's patches and README. The plain APK has
the same release launcher and TLS setup with the timing patch removed.

Build from the scratch checkout root. Align and sign both unsigned APKs
with the Android SDK's `zipalign` and `apksigner` using the same ephemeral
QA signing key. Verify the signature and APK SHA-256 before installation.

```sh
./gradlew --init-script samples/server/publish-text-layoutlib.init.gradle.kts :producer-text-layoutlib:publish
./gradlew --no-daemon -p samples/server installDist
./gradlew --no-daemon -p samples/app -PssrComposeSampleServer=wss://127.0.0.1:8792 assembleCurrentRelease
```

Start the patched sample server with `SSRCOMPOSE_SAMPLE_HOST=127.0.0.1`,
`SSRCOMPOSE_SAMPLE_PORT=8792`, `SSRCOMPOSE_QA_TLS_KEYSTORE` set to the local
`qa-server.p12`, `SSRCOMPOSE_QA_TLS_PASSWORD_FILE` set to the local
`qa-server-pass.txt`, and `SSRCOMPOSE_QA_TLS_ALIAS=qa-server`. The replay
helper `scripts/start-qa-server.py` passes those five variables. Set
`ANDROID_SERIAL` to the dedicated test device's serial and run
`adb -s "$ANDROID_SERIAL" reverse tcp:8792 tcp:8792`. For each APK, install
with `adb install -r` on that serial and run
`adb -s "$ANDROID_SERIAL" shell cmd package compile -m speed -f dev.tonholo.ssrcompose.samples.app`.
Check the installed APK hash and speed-compiled, non-debuggable state.

Run these commands from the unpacked fixture with `ANDROID_SERIAL` set.
The runner clears `logcat` before each leg and stops if that fails. It
launches `Sc020Activity` on `rows-1000` with the given flags and a device
label unique to that launch, waits for `SC020_DONE` with that exact label,
and pulls that launch's TSV and metadata. It requires `--record` and
`--trace` on every invocation, including Arm A. The `--atrace` mode also
starts and stops `atrace` with buffer 12288, the sample package, and the
`view dalvik sched freq` categories.

```sh
python3 scripts/sc020-runner.py --label armA-plain --record false --trace false --warmup 5 --measure 60 --plain-apk --gfxinfo
python3 scripts/sc020-runner.py --label armB-recorder --record true --trace false --warmup 5 --measure 60 --gfxinfo
python3 scripts/sc020-runner.py --label armC-leg1 --record true --trace true --atrace --warmup 5 --measure 60
python3 scripts/sc020-runner.py --label armC-leg2 --record true --trace true --atrace --warmup 5 --measure 60
python3 scripts/sc020-runner.py --label armC-leg3 --record true --trace true --atrace --warmup 5 --measure 60
python3 scripts/sc020-runner.py --label armB-recorder-r2 --record true --trace false --warmup 5 --measure 60 --gfxinfo
```

Regenerating ephemeral keys produces different APK signatures and SHA-256
values. The source patches match the measured run. On a fresh checkout,
`scripts/run-tls-smoke.py` creates `logs/` before opening the server log.
`scripts/sc020-runner.py` validates labels, clears only that label's stale
remote trace before starting `atrace`, and exits nonzero if stop or pull
fails. Until a stop succeeds, any failure, timeout or interruption leads to a
bounded cleanup stop attempt and best-effort diagnostic pulls, without deleting
the remote trace. A second attempt writes to a separate `.retry` file on the
device.

For a fresh capture, run `scripts/analyze-perfetto-windows.py` on the three
trace and TSV pairs, then pool per-update timings without a GC CSV or clock
offset (with `frameSeq` local to each `--leg` and nearest-rank ceiling
percentiles):

```sh
python3 scripts/analyze-sc020.py --leg logs/armB-recorder.tsv --leg logs/armB-recorder-r2.tsv
python3 scripts/analyze-sc020.py --leg logs/armC-leg1.tsv --leg logs/armC-leg2.tsv --leg logs/armC-leg3.tsv
```

Add the GC CSVs only after checking which OS thread ran the updates and that
the recording and the trace line up on the same clock, and pass the verified
offset for each leg. The fixture README explains why its scheduling scan is not
that check.

The next commands are the historical recipe. They reproduce the table from the
archived December 20, 2026 files. Their `0` offset rests on the heuristic scan,
so the two GC rows are not a verified split:

```sh
python3 scripts/analyze-sc020.py --leg logs/armB-recorder.tsv --leg logs/armB-recorder-r2.tsv
python3 scripts/analyze-sc020.py --leg logs/armC-leg1.tsv logs/armC-leg1.gc.csv 0 --leg logs/armC-leg2.tsv logs/armC-leg2.gc.csv 0 --leg logs/armC-leg3.tsv logs/armC-leg3.gc.csv 0
```

The table above reports completed updates in the 60-second window. Across
all five scored legs, there were `0` decode-without-reconcile rows, `0`
reconcile-without-apply rows, `droppedCount=0`, and one warmup-boundary
straddle (`armB-recorder-r2` `frameSeq=7`, revision `6`: `decode`
`inMeasureWindow=false`, `reconcile` and `apply` `inMeasureWindow=true`,
summed into revision `6` as `248.281 ms`). Because `Sc020Activity` clears
the recorder at timer end without draining an in-flight worker update,
recorded samples alone cannot certify a `PASS` when end-of-window coverage
is unproved.

GC-free and GC-affected splits appear only when every `--leg` provides an
existing GC CSV and an explicit clock offset in nanoseconds, even when it
is `0`. The analyzer cannot check that value. Plain no-CSV calls stay
supported without GC splits. The analyzer rejects any scored leg with zero completed steady-state
updates or non-increasing/duplicate `decode` `frameSeq` values (each
archived capture was one continuous conversation with `decode` `frameSeq`
strictly increasing from `1`, while `reconcile` retries legitimately share
one `frameSeq`). The fixture README's Requirements section lists the
measured tool versions (`adb`, `android`, `trace_processor_shell`,
`python3`, host cores) and full setup and single-leg commands.
