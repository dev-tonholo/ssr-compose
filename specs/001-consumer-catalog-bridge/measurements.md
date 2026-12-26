# Update pipeline measurements

This file holds the experiment details for the as-shipped check of #444 and for the SC-017 and SC-019 release checkpoints. The compact outcomes, and what is still open, are in [research.md](design/R20-child-lambda-drawing.md#as-shipped-benchmark-t145-open) and [research.md](design/T141-placing-near-the-viewport.md#release-checkpoints-sc-017-and-sc-019). The raw files are in the ignored `.crew/` folder. The #444 raw file list is in its own section near the end.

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

## SC-017 and SC-019 release checkpoints, Moto G6

On 2026-12-20 UTC, QA ran both checkpoints on the Moto G6 (Android 9,
API 28, 60 Hz) from main `683103dd2eb2d71dda4dc09155c0a7ba9a1a0b0b`.
The APKs were `currentRelease` builds with local timing code, signed with
a temporary key, verified as non-debuggable and speed-compiled. All numbers
in this section come from one server change per second, except the
`rows-100` fixture. For `rows-1000`, that change is the top ticker, not one
of the 1,000 rows.

| Criterion | Scope of this run | Result |
|---|---|---|
| SC-017 | `rows-1000` ticker diagnostic, 1 s, loopback WSS. The one-row mutation that SC-017 asks for was not measured in this run. | Diagnostic only. The frame budget was missed for the ticker workload. SC-017 has no result from this run. |
| SC-019, one document | `home-1000`, 1 s, real Wi-Fi WSS, unchanged size | Pass, for unchanged-size ticks only |
| SC-019, draw latency under 100 ms median | Same legs | Fail |

This does not cover the 16 ms upper rate, SC-018 or SC-021. The one-row
mutation that SC-017 requires was measured later on 2026-12-20, see
[the single-row result](#sc-017-single-row-result-moto-g6). T145 stays open.

The fixture for that mutation is the `single-row-1000` case: 1,000 rows built
like `rows-1000`, no ticker above them, and one update per second that changes
only the text of row 1. `single-row-100` is the same screen at 100 ms.
`single-row-1000` was measured later, see [the single-row result](#sc-017-single-row-result-moto-g6).
`single-row-100` has not been measured.

`run-update-matrix.sh` does not run `single-row-1000` by default. Name it with
`CASES=single-row-1000`. The app counts shown updates from the tick values of
its tickers, and this case keeps those fixed. So the matrix reports no shown
updates, no change latency and no server CPU per shown update for it. Frames,
heap, garbage collections and bytes received are still reported. SC-017 for
this case is measured with a trace of the main thread.

### SC-017 main thread totals on the `rows-1000` ticker

The screen has 2,003 nodes and a JSON frame of about 354 to 356 KB. Each
tick changes the top ticker above 1,000 rows that do not change. Their
text and indexes are fixed, and the top ticker is the only changing value
in `RowsScreen` (`ProbeScreens.kt`, lines 100 to 118 at `683103dd`). The
reconcile log records 3 changed nodes and 1 changed app component per tick.
Which nodes those are is not recorded here. Each leg had 5 seconds of
warmup and 60 seconds of measurement. Revisions up to 3, the initial
document and revisions outside the measure window are left out. Percentiles
are nearest rank.

Two figures are readings of "the app's main thread" in SC-017. Neither is
picked here as the meaning of that phrase. Each value is a total over one
observation window, or over the frames that overlap it:

- Full-window CPU is the main thread's total `Running` time from the start of
  one `apply` to the start of the next, about 1 second. It includes every
  main thread task in that window, so it can count work the update did not
  cause.
- Apply-and-frame wall time is the total merged length of the `apply` spans
  and every `Choreographer#doFrame` slice that overlaps that window. It misses
  main thread work outside those slices, such as `confirm` and measurement,
  and its frames can hold unrelated work.

These totals cannot assign time or frames to the update. This limit comes
from how the totals are measured. It is separate from the workload
difference: the ticker changes a value above the rows, and the one-row
mutation is measured separately in [the single-row result](#sc-017-single-row-result-moto-g6).

| Leg and split | Updates | Full-window CPU median / p95 / max (ms) | Runnable median (ms) | Apply-and-frame wall median / p95 / max (ms) |
|---|---:|---|---:|---|
| 1, all | 60 | 98.875 / 138.503 / 234.665 | 0.685 | 76.770 / 113.238 / 153.015 |
| 1, GC-free | 10 | 84.890 / 100.277 / 100.277 | 0.582 | 56.599 / 76.770 / 76.770 |
| 1, GC-affected | 50 | 126.456 / 139.552 / 234.665 | 0.714 | 99.961 / 114.243 / 153.015 |
| 2, all | 59 | 127.381 / 140.156 / 146.913 | 0.764 | 102.887 / 115.111 / 116.028 |
| 2, GC-free | 10 | 86.615 / 99.653 / 99.653 | 0.764 | 59.098 / 81.405 / 81.405 |
| 2, GC-affected | 49 | 131.318 / 140.156 / 146.913 | 0.720 | 110.288 / 115.111 / 116.028 |
| 3, all | 59 | 129.615 / 143.824 / 147.946 | 0.660 | 87.053 / 117.872 / 120.579 |
| 3, GC-free | 11 | 89.598 / 98.469 / 98.469 | 0.455 | 60.432 / 78.904 / 78.904 |
| 3, GC-affected | 48 | 133.221 / 143.824 / 147.946 | 0.715 | 106.337 / 117.872 / 120.579 |

An update is GC-affected when any `HeapTaskDaemon` slice touches its
window. That is a different rule from the one in the #444 check, so do not
compare the two. With 10 or 11 GC-free updates, p95 is the maximum.

Frame lengths come from `FrameMetrics` `TOTAL_DURATION`, one value per
frame, with no dropped reports. The plain control has the frame recorder
but no consumer timing code and no atrace.

| Run | Frames | Median / p95 / max (ms) | Over 16.7 ms | Over 33 ms |
|---|---:|---|---:|---:|
| Plain control | 236 | 26.157 / 102.271 / 108.333 | 134 | 89 |
| Traced leg 1 | 240 | 26.283 / 103.025 / 117.691 | 141 | 85 |
| Traced leg 2 | 240 | 26.568 / 104.393 / 117.760 | 138 | 92 |
| Traced leg 3 | 240 | 28.880 / 107.227 / 114.039 | 141 | 99 |

On this ticker diagnostic, both totals are far above 8 ms median and 16 ms
p95, also in the GC-free updates. They are not the cost of one update, so
they do not decide SC-017. The 85 to 99 traced frames per leg longer than
33 ms miss the frame limit for this ticker workload. Those overlapping
frames cannot be assigned to the update. The main thread spent little time
waiting for a CPU (runnable median under 1 ms), so the wall times are not
mostly scheduler wait. The plain control recorded 89 frames over 33 ms without
the consumer timing patch or atrace, so long frames occur in the plain build.
The separate runs leave unmeasured how much the consumer timing patch and
atrace affected the traced frame counts and durations. The control has no CPU
trace, so it supports only the frame length result.

#### Coverage caveat

The lifecycle recorder holds 4,096 events and filled up on the large
screens. It dropped 58,352 to 59,359 events on `rows-1000` and 2,384 on
`nodes-1000`. The analyzer written for it covered only 3 revisions of
`rows-1000` leg 1. It counts `apply`, `confirm` and frames up to the
acknowledgement, and gave a 70.232 ms wall median and a 65.072 ms CPU
median. The tables above come from a second analyzer. It takes revision
boundaries from the SC-020 recorder, which dropped nothing, and thread
states and framework slices from the traces. Application trace sections
do not appear in this non-debuggable build. The peak clock match between
the recorder and the trace was at 0 ms offset.

### Larger screen at the same tick

`nodes-1000` has 5,052 nodes and about 837 KB of JSON, with the same 3
changed nodes. This compares two sizes only. It is a diagnostic, not a
completed size series. All 60 updates in both `nodes-1000` legs were
GC-affected, so compare them with the `rows-1000` all or GC-affected rows.

| Figure | `rows-1000`, three legs | `nodes-1000`, two legs |
|---|---|---|
| Full-window CPU median (ms) | 98.875 to 129.615 | 136.178 to 175.756 |
| Full-window CPU p95 (ms) | 138.503 to 143.824 | 215.012 to 216.336 |
| Apply-and-frame wall median (ms) | 76.770 to 102.887 | 108.995 to 132.110 |
| Apply-and-frame wall p95 (ms) | 113.238 to 117.872 | 173.831 to 177.199 |
| Frame median (ms) | 26.283 to 28.880 | 46.784 to 47.904 |
| Frames over 33 ms | 85 to 99 | 137 to 138 |

The `rows-100` fixture changes the top ticker every 100 ms above 1,000
unchanged rows. In both 60 second legs no update was shown: every
pending decision was unconfirmed, every acknowledgement said
`shown=false`, and nothing was drawn. Its short frames therefore say
nothing about update cost. The cause was not isolated. The case with 100
rows at 1 second was not run, and no 100-row fixture exists. No size or
rate requirement is accepted from these runs.

### SC-019 on real Wi-Fi

The phone reached the server over the local network with TLS. There was no
`adb reverse`: the list was empty before and after each leg. The server saw
one non-loopback peer per leg, and the QA report records that it was the
phone's Wi-Fi address. It also records a validated 5 GHz network on the
same subnet as the server, and a listener bound to that one address. Those
two readings were not saved as raw output.

Three legs ran without the frame recorder and a fourth ran with it. Each
had 5 seconds of warmup and 60 seconds of measurement. A 10 second smoke
run is not counted.

In the scored windows, 237 ticks (60, 59, 59 and 59) kept the same
component size and slot space, and each was shown from one document. There
was no `shown=false`, no producer read request, no correction revision and
no second `Screen` for a tick. No tick in a scored window changed size, so
the round trip that SC-019 allows was not measured there. During warmup,
each leg did not show revisions 1 and 3. Revision 3, where the ticker grew
from `0` to 13 digits, got a second `Screen` (revision 4) for the same
tick.

Latency runs from the server's tick time to a timestamp taken in the
ticker's `drawWithContent` on the phone, right after `drawContent()`, at
the first recorded draw of each value. The clock offset is the one from the
shortest of 20 `/clock` pings before the run. Another 20 pings after the
run give the drift.

| Leg | Draw median / p95 / max (ms) | Median / p95 without the first tick (ms) | Clock RTT before, min / median / p95 (ms) | Offset uncertainty (ms) | Drift (ms) |
|---|---|---|---|---|---:|
| 1 | 144.156 / 261.454 / 1153.943 | 140.580 / 258.884 | 7.147 / 8.192 / 9.771 | +/-3.574 | +0.012 |
| 2 | 160.069 / 272.682 / 2764.869 | 160.069 / 272.682 | 6.898 / 8.023 / 9.427 | +/-3.449 | -0.439 |
| 3 | 146.728 / 278.717 / 2496.353 | 146.728 / 278.717 | 6.334 / 8.276 / 10.944 | +/-3.167 | +0.209 |
| 4, frame recorder on | 141.918 / 290.662 / 2399.432 | 141.918 / 290.662 | 7.125 / 8.083 / 11.192 | +/-3.562 | -0.358 |

| Leg | Clock RTT after, min / median / p95 (ms) | Offset uncertainty after (ms) |
|---|---|---|
| 1 | 9.582 / 11.028 / 12.842 | +/-4.791 |
| 2 | 8.529 / 11.446 / 17.156 | +/-4.265 |
| 3 | 9.178 / 11.045 / 13.316 | +/-4.589 |
| 4 | 8.946 / 10.995 / 14.324 | +/-4.473 |

Every drift is smaller than either uncertainty.

The raw figures cover 61, 60, 60 and 60 recorded ticks. The recorder starts
with the measure window. The first entry of each leg has a tick time from
before that window, about 1.1 s earlier, so its latency reads 1.09 to 1.19 s.
That is most likely a redraw of a value that was already on screen. Both medians, raw (141.918 to 160.069
ms) and without that entry (140.580 to 160.069 ms), miss the limit of under
100 ms. The one-document result passes and the latency result fails.

The end of draw is not the time the pixels are on screen. In leg 4,
`SwapBuffers` had a 3.232 ms median and 4.384 ms p95, and display scanout
at 60 Hz comes after it. Neither is added to the draw figures. Leg 4 frames
had a 13.850 ms median, 24.464 ms p95 and 27.924 ms max, with none over
33 ms.

These observations are diagnostics, and none is a proven root cause:

- In leg 1, the time from the start of `apply` to the draw was 57.633 ms
  median and 64.907 ms p95. It includes the wait to confirm the document.
- Besides the first entry, legs 2, 3 and 4 each had one tick over 1 s:
  2,764.869, 2,496.353 and 2,399.432 ms, at entries 3, 4 and 23.
- For the leg 2 tick, the `apply` of revision 10 started 3,559.749 ms after
  that of revision 9, then drew 56.908 ms later. A network or radio stall is
  one possible reading. The other two were not traced. All stay in the
  figures.

### SC-017 and SC-019 commands

The run used an isolated checkout at `683103dd` with four local patches (the
TLS server and wire log, a producer recorder, consumer recorders and a
release overlay with `CheckpointActivity`). These commands cannot be run
from this repository alone. The patches, overlays, runner and analyzer
scripts are not published. The temporary TLS and signing keys were deleted
after QA. The exact Gradle build commands were not recorded. A repeat needs
all of those and gives different APK hashes.

| APK | SHA-256 |
|---|---|
| SC-017 plain control | `e50af1fd01f5aafafec6df8c5987b69cda3a9c2b185a36999e2cb96acdd0deec` |
| SC-017 traced | `516b39d124b481edc8d30ed8bdf44b5baf8e311807dce8d147fce9189e841031` |
| SC-019 | `da58653966796fb8b8ac392928919c37bb5a418a7f92048e1642a5b4f748e1dc` |

| Local patch on `683103dd` | SHA-256 |
|---|---|
| `01-server-tls-and-wire.patch` | `11c9e44855c08c8890816c9cdd4c3ce345087b9b36057d8b9a4c074015233fbe` |
| `02-producer-sc019.patch` | `860d41aa361533ec68d93f57786ce8f804649e205b9e604ea2400776cb984e6a` |
| `03-consumer-sc017-sc019-sc020.patch` | `3dc7e02bc507a286fe61b43d766060fdaf3725d3344930d8c018353733c20bcc` |
| `04-release-overlay-non-secret.patch` | `74e46532f30bc2d7b72e2da0270bdb3de1cbc08f9428045350a950f02fa1d7d1` |

The plain control was built without the consumer patch.

Each APK was installed and compiled with:

```sh
adb -s <device-serial> install -r <apk>
adb -s <device-serial> shell cmd package compile -m speed -f dev.tonholo.ssrcompose.samples.app
```

The sample server took `SSRCOMPOSE_SAMPLE_HOST`, `SSRCOMPOSE_SAMPLE_PORT`
and, from the local patch, `SSRCOMPOSE_QA_TLS_KEYSTORE`,
`SSRCOMPOSE_QA_TLS_PASSWORD_FILE`, `SSRCOMPOSE_QA_TLS_ALIAS` and
`SSRCOMPOSE_QA_SERVER_LOG`. SC-017 used `127.0.0.1:8792` with
`adb -s <device-serial> reverse tcp:8792 tcp:8792`. SC-019 used
`<lan-ip>:8793` with `SSRCOMPOSE_QA_TLS_ALLOWED_LAN_HOST=<lan-ip>` and
`SSRCOMPOSE_QA_TLS_ALLOWED_PEER_IP=<phone-ip>`.

A traced SC-017 leg started atrace, launched the activity, and stopped
atrace after the app logged `CHECKPOINT_DONE`:

```sh
adb -s <device-serial> shell atrace --async_start -b 12288 -a dev.tonholo.ssrcompose.samples.app view dalvik sched freq
adb -s <device-serial> shell am start -W -S -n dev.tonholo.ssrcompose.samples.app/.CheckpointActivity --es screen rows-1000 --es label <label> --ei warmupSeconds 5 --ei measureSeconds 60 --ez record true --ez trace true --ez frameMetrics true --ez tickLatencies false --ez clockPings false
adb -s <device-serial> shell atrace --async_stop -o /data/local/tmp/<label>.atrace
```

The plain control passed only `screen`, `label`, the two durations and
`--ez frameMetrics true`. An SC-019 leg used:

```sh
adb -s <device-serial> shell am start -W -S -n dev.tonholo.ssrcompose.samples.app/.CheckpointActivity --es screen home-1000 --es label <label> --ei warmupSeconds 5 --ei measureSeconds 60 --ez record true --ez trace false --ez frameMetrics false --ez tickLatencies true --ez clockPings true
```

Leg 4 set `frameMetrics` to `true`. The analyses can be rerun as follows,
with `<logs>` for the retained log folder:

```sh
python3 -I analyze-sc017-full.py --sc020 <logs>/<label>.tsv --frames <logs>/<label>.frames.tsv --trace <logs>/<label>.atrace --json-out <out>.json
python3 -I analyze-sc017-main.py --lifecycle <logs>/<label>.lifecycle.tsv --frames <logs>/<label>.frames.tsv --trace <logs>/<label>.atrace --json-out <out>.json
python3 -I analyze-sc019.py --server-wire <logs>/<label>.server-wire.tsv --consumer-lifecycle <logs>/<label>.lifecycle.tsv --ticks <logs>/<label>.ticks.tsv --clock <logs>/<label>.clock.tsv
```

The SC-017 analyzers call Perfetto's `trace_processor_shell` from
`~/.local/share/perfetto/prebuilts/`.

The frozen report, the logs, traces, patches, scripts and APKs stay in the
local crew folder `.crew/372-sc017-sc019/`. `receipt/REPORT.md` there is a
copy of the QA report (SHA-256
`5eb90a4092adb2c4740064f6c79a30586b5ed59d2828d0646c243a97d71c1d1c`), and
`receipt/SHA256SUMS` lists the checksums of 153 retained files (SHA-256
`e0b4beac120c2a7a47e72bffada93caad73d71586e7816c8df63cc8f59b9e4e0`). The
raw logs hold network and device identifiers and are not published.

## SC-017 single-row result, Moto G6

On 2026-12-20 UTC, QA measured the one-row change on the Moto G6 (Android 9,
API 28, 60 Hz, night mode on, USB power). The revision was
`0e0c60cc7e9961a3b36db2a8b08f81e4673a7e9e`, the PR #462 branch. Its library
code was equal to main `af0dccb4`. Main has changed since, see the end of this
section. The app was a `currentRelease` build, not
debuggable and speed-compiled, with recorder and trace code added. The server
ran on a Mac and the app connected over loopback WSS through `adb reverse`.

The case was `single-row-1000`: 1,000 rows, one update per second that changes
only the text of row 1. QA ran four scored legs (`single-1` to `single-4`),
two untraced controls of the same screen without the recorder (`control-1`,
`control-2`), two `rows-1000` legs for comparison (`rows-1`, `rows-2`) and one
smoke leg that is not scored. Each leg had a 10 second warmup and a 60 second
window.

### What is counted

Every count below was recounted from the per-leg `events.tsv` and `frames.tsv`
files, with the matching rule of the analyzer.

| Population, scored `single-row-1000` legs | `single-1` | `single-2` | `single-3` | `single-4` | Total |
|---|---|---|---|---|---|
| Updates received and shown, none declined | 59 | 60 | 59 | 59 | 237 |
| Complete updates | 58 | 59 | 58 | 58 | 233 |
| Frames in the window | 118 | 118 | 118 | 118 | 472 |
| Frames matched to a complete update | 116 | 118 | 116 | 116 | 466 |
| Updates with main-thread figures | 0 | 59 | 58 | 58 | 175 |

- An update starts when the app starts to decode its message (the decode
  start) and ends at the next decode start. The last
  update of a window has no next one, so it is shown but not scored. That is
  why 237 updates were shown and 233 are complete.
- The 6 frames that match no complete update are the last two frames of
  `single-1`, `single-3` and `single-4`, which belong to that last update. In
  `single-2` the 60th update decoded at 59.99 s, after the last recorded frame
  at 59.3 s, so none of its frames are in the window and none are left over.
- Main-thread figures come from the trace. The trace of `single-1` is left out
  because its two sync marks differ by 2.090 ms, over the 2 ms rule. Its
  updates and frames are in every other count. The traces are not in the
  repository, so the sync check and the slice times were not recounted. The
  count, median, 95th percentile and maximum of the 175 per-update values were
  checked against the analysis output, and are the results below.
- The controls have no recorder, so they have no updates. Each has 120 frames
  in 60 groups of two, one group per second, and 240 frames in 120 groups
  together. Frame figures are the only figures they give.
- The two `rows-1000` legs have 59 updates shown, 58 complete, 238 frames
  each, of which 232 match a complete update. The trace of `rows-1` is left out
  for the same rule (2.088 ms), so `rows-1000` has 58 updates with
  main-thread figures, all from `rows-2`.

### Results

Two kinds of figure appear below, and they are not compared with each other.
The main-thread figure comes from the trace. For one update it is the time the
main thread was in the scheduler state Running, from the update's decode start
to the next decode start (`running_in` in the analyzer sums only `Running`). It
counts everything the main thread ran in that interval, including work that
does not belong to the update. Time spent runnable but not running (median
0.13 ms, 95th percentile 0.66 ms, maximum 6.9 ms per update) and blocked time
are left out. The frame figures come from the frame metrics of the app, which
exist with or without the trace. A frame's total time is the platform total
duration of the frame, from its intended vsync to its end. Its UI time is the
sum of the input, animation, layout and measure, and draw durations of the
frame, which is elapsed time on the main thread, not running time.

| Part of SC-017 | Limit | Result | Counted | Verdict |
|---|---|---|---|---|
| Main thread per update, median | 8 ms | 46.0 ms | 175 updates | NO-GO |
| Main thread per update, 95th percentile | 16 ms | 49.7 ms | 175 updates | NO-GO |
| No frame longer than 33 ms | none | every update has one | 233 of 233 complete updates | NO-GO |
| Work grows with what changed, not with the screen | none | no smaller screen with the same change was run | not counted | INCOMPLETE |

The lowest of the 175 updates took 41.8 ms and the largest 83.5 ms, so every
update is over both main-thread limits. Counting only from the decode start to
the end of the update's last frame, the median is 42.9 ms, the 95th percentile
46.0 ms and the maximum 80.6 ms, so the choice of interval does not change the
verdict. The traced `rows-1000` leg that was
kept (`rows-2`) had a median of 95.2 ms over its 58 updates. Its change alters
a size, so it adds a confirm step and two more frames, and it cannot stand in
for a smaller screen. SC-017 for a smaller screen with the same one-row change
is still open.

Frames over 33 ms, by frame total time. A group is the two frames of one
update, or of one second in the controls.

| Legs | Frames | Over 33 ms | Groups | Groups with a frame over 33 ms | Longest |
|---|---|---|---|---|---|
| 4 traced scored legs | 472 | 326 | 236 | 236 | 81.6 ms |
| 2 untraced controls | 240 | 125 | 120 | 120 | 49.1 ms |

In the traced legs, 323 of the 466 matched frames are over 33 ms, and each of
the 233 complete updates has at least one. The first frame of a group is over
33 ms in all 236 traced groups and all 120 control groups. The second frame is
over 33 ms in 90 traced groups and 5 control groups.

The first frame does the work. Its UI time has a median of 38.6 to 41.4 ms per traced leg and 33.2 and 37.1 ms
on the untraced controls, with a lowest value of 32.6 ms. The second frame
does almost nothing itself (median 0.4 to 0.6 ms per leg). It gets its vsync
stamp while the first frame is still running and ends 4.2 to 4.8 ms after it
(median per leg). The two frames overlap in time, so per-frame main-thread
figures are not additive.

Main thread running time of the first frame, mean over the 175 traced updates,
by innermost trace slice:

| Slice | ms |
|---|---|
| `AndroidOwner:measureAndLayout` | 20.1 |
| `Compose:recompose` | 10.1 |
| `AndroidOwner:draw` | 7.0 |
| `Compose:applyChanges` | 1.0 |
| Outside any slice | 0.9 |
| `TextStringSimpleNode::measure` | 0.6 |

These six rows add up to 39.6 of the 41.5 ms of the first frame. Over the whole
update, 5.8 ms is outside any slice, 4.9 ms more than in the first frame.
RenderThread takes about 4.4 ms per frame (mean render time of the 350 frames
of the 175 traced updates) and is not part of the main-thread figure. This section names no cause in the
library. The diagnosis is recorded on
[#343](https://github.com/dev-tonholo/ssr-compose/issues/343).

### Limits of these numbers

- Main-thread running time was measured only with the trace and recorder on,
  and its cost was not measured. The only hint is the total time of the first
  frame: median 42.1 and 38.2 ms on the two untraced controls against 43.9 to
  46.6 ms on the four traced legs. The legs differ from each other by up to
  3.9 ms on the controls and 2.7 ms on the traced legs, so this is a hint that
  the traced figures may be a little high, not an estimate of by how much.
- The sample app's ticker binding gives each of the 1,000 rows its own draw
  modifier and callback. Its cost was not measured. The first frame's median
  total time is 38 to 47 ms per leg, only 5 to 14 ms over the 33 ms frame
  limit, so the binding could be part of that margin. The longest frames are
  the firmest evidence.
- One device, one Android version, one update per second. Nothing was measured
  at the 16 ms update rate.

The NO-GO above is for the build that ran, `0e0c60cc`. The branch has since been
rebased on main, which holds the consumer change of #453: the app sends the
measured viewport of the screen when it opens it, instead of the window's. That
change was not in the measured build, and the rebased consumer was not
measured. This section does not claim that the timing carries over to it.

The server commits of PR #462 after `0e0c60cc` change only how the server
composes the screen, with their tests and docs. Before the rebase, a test
compared what the server sends between `0e0c60cc` and the head of the branch:
the first document and three updates of `single-row-1000`, and the first
document of `rows-1000`. They are identical. Both sides were opened with the
same viewport, a fixed 400 by 800 of the test, not the viewport the phone
measures. So the comparison covers only what the server sends for the same
inputs, and says nothing about the documents for the phone's own viewport or
about timing. `single-row-100` has not been measured. T145 stays open.

### SC-017 single-row commands

The run used an isolated checkout with four local patches and two replaced
files. These commands cannot be run from this repository alone. The patches,
the two files, the runner and analyzer scripts and the raw captures are not in
the repository. The temporary TLS and signing keys were deleted after QA. A
repeat gives different APK hashes. Steps that are the same as in
[SC-017 and SC-019 commands](#sc-017-and-sc-019-commands) are linked, and only
the difference is given.

| Local input | SHA-256 |
|---|---|
| `01-common-recorder.patch` | `9e7235636ee619a111c071e641ca3dfa3d01776a26bb32217f5fb0e93b80e431` |
| `02-common-app-overlay.patch` | `f35ec536235c64135facee4dfe7609f5dbea9acccea0d90677774806d7f0315c` |
| `03-base-hooks.patch` | `1d02f82d85df2217613d5edf5d027e77b5ab50ee5a5e9e45777d97f4cffd460c` |
| `05-server-loopback-tls.patch` | `e7a3d87eb9651bc16d3ee424d4bd090d25d4714fc63c9a931dce0f57a1919f15` |
| `T149Activity.kt`, replaces the overlay's | `6ddb0b99779ed35c62184e9f0ba0ee133001496f3f8ead979fed00e3447c0cfc` |
| `QaArm.kt`, replaces the hooks patch's | `0295b86a0b49e6c929c2531c11256c9c53480ce5581c82e65832fbe0ccf8af3e` |
| Signed APK | `469e38a6fae0ac967a6730c823841712d2cff98fd5964be3bbddbce6832021f2` |
| Unsigned APK | `b378c2902a1d7ca741a55997f2808882be78e0d463c2dc33f4079c3eebf17a34` |
| Server distribution (tar) | `3a59bc11906e3e5437311354a1fc11f4eb9275390baf497387f2f19d14a14afc` |

The source was the PR #462 revision, patched and then given the two files:

```sh
git -C <build> checkout -q 0e0c60cc7e9961a3b36db2a8b08f81e4673a7e9e
git -C <build> apply 01-common-recorder.patch 02-common-app-overlay.patch 03-base-hooks.patch 05-server-loopback-tls.patch
cp T149Activity.kt <build>/samples/app/src/release/kotlin/dev/tonholo/ssrcompose/samples/app/T149Activity.kt
cp QaArm.kt <build>/consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/qa/QaArm.kt
```

Three Gradle builds followed, each with `ANDROID_HOME=<android-sdk>` and
`--console=plain`, and each ended with `BUILD SUCCESSFUL`. The first ran the
`publish` task of the layoutlib text engine module, but that task ended
`UP-TO-DATE` and published nothing, so it was not needed. The second built the
server distribution, and the build log shows the layoutlib module compiled and
packed by the included repository build, which is where the text engine jars
in the distribution came from. The third builds the release app, with the
server URL of the loopback tunnel. The run did not use the init script of the
shared steps, and the two commands below are enough to get a working server.
The server log of the smoke leg starts with `Layoutlib text engine started`,
so layoutlib measured the server text:

```sh
<build>/gradlew -p <build>/samples/server installDist --console=plain
<build>/gradlew -p <build>/samples/app assembleCurrentRelease -PssrComposeSampleServer=wss://127.0.0.1:8792 --console=plain
```

`sign-and-verify.py <unsigned.apk> <signed.apk> <keystore.p12> <pass-file>`
then aligned and signed the app with build-tools 37.0.0 (`zipalign -f -p 4`,
`apksigner sign` with a PKCS12 key, `apksigner verify --print-certs`) and used
`aapt2 dump badging` to check that it is not debuggable. The app id is
`dev.tonholo.ssrcompose.samples.app.t149`, and the replaced activity calls the
hidden `Trace.setAppTracingAllowed(true)` so that Compose trace sections
appear in a release build on API 28.

The server ran as in the shared steps, from the installed distribution, with
`SSRCOMPOSE_SAMPLE_HOST=127.0.0.1`, `SSRCOMPOSE_SAMPLE_PORT=8792` and the
`SSRCOMPOSE_QA_TLS_KEYSTORE`, `SSRCOMPOSE_QA_TLS_PASSWORD_FILE` and
`SSRCOMPOSE_QA_TLS_ALIAS=qa-server` variables, through `serve.py`. The tunnel,
install and compile commands equal the shared ones, with this app id:

```sh
adb -s <device-serial> reverse tcp:8792 tcp:8792
adb -s <device-serial> install -r <signed.apk>
adb -s <device-serial> shell cmd package compile -m speed -f dev.tonholo.ssrcompose.samples.app.t149
```

The legs ran in this order, each with `leg.py <label> <screen> <traced|plain>`:
`smoke`, `single-1`, `rows-1`, `control-1`, `single-2`, `single-3`,
`control-2`, `rows-2`, `single-4`. The screen was `single-row-1000`, except
`rows-1` and `rows-2`, which used `rows-1000`. The smoke leg also took
`--shots`. The controls were `plain` and
every other leg was `traced`. A traced leg ran these device commands:

```sh
adb -s <device-serial> shell atrace --async_start -b 12288 -a dev.tonholo.ssrcompose.samples.app.t149 view dalvik sched freq
adb -s <device-serial> shell am start -W -S -n dev.tonholo.ssrcompose.samples.app.t149/dev.tonholo.ssrcompose.samples.app.T149Activity --es screen <screen> --es label <label> --ei warmupSeconds 10 --ei measureSeconds 60 --ez record true
adb -s <device-serial> shell atrace --async_stop -o /data/local/tmp/sc017-<label>.atrace
adb -s <device-serial> pull /data/local/tmp/sc017-<label>.atrace <logs>/<label>.atrace
```

A plain control sent no `atrace` command and passed `--ez record false`, so it
wrote no `events.tsv` and no trace. Each leg waited for the status file to read
`done`, then pulled `<label>.status`, `<label>.meta.txt`, `<label>.frames.tsv`
and `<label>.ticks.tsv`, plus `<label>.events.tsv` for traced legs, from
`/sdcard/Android/data/dev.tonholo.ssrcompose.samples.app.t149/files/t149/`.
The runner first checked that `accessibility_enabled` was 0, and it stopped the
app after the leg. After the last leg the app was uninstalled and the tunnel
removed with `adb -s <device-serial> reverse --remove tcp:8792`.

The analysis used Perfetto trace processor `v55.3-df2b6e4be`. The first
command writes the analysis files. `tables.py` reads those and the frames files
of the legs. `first_frames.py` reads only the frames files of the folders it is
given, and skips the `rows-1000` legs:

```sh
python3 -B analyze_sc017.py <trace_processor_shell> <analysis> single-1=<logs> single-2=<logs> single-3=<logs> single-4=<logs> rows-1=<logs> rows-2=<logs> control-1=<logs> control-2=<logs> --pool single=single-1,single-2,single-3,single-4 --pool rows=rows-1,rows-2 > <analysis>/all.txt
python3 -B tables.py <analysis> <logs>
python3 -B first_frames.py <smoke-logs> <logs>
```

`analyze_sc017.py` imports its sibling `analyze_t149.py`, so both must be in
one folder. The frozen report, the logs, traces, patches, scripts and APKs stay
in a local QA folder, and the raw logs hold device and network identifiers, so
none of it is published.

## Raw QA files for #444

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

## T149 confirmed form off the main thread, Moto G6 (#459)

This section records the paired device check and the garbage collection check of [T149](design/R20-working-by-change.md#t149-459-the-confirmed-form-is-prepared-off-the-main-thread). The T149 design links here and repeats no figure. The runs compare T149 with its own base on three workloads. They do not qualify SC-017 to SC-021, which stay open under T145, and no figure here is set against a limit of the spec.

A figure read from the in-app recorder is measured. A statement marked inferred is a reading that no capture proves. The runs' QA reports, raw legs and traces are not in the repository; every figure below comes from those reports.

### Revisions and set-up

| Item | Value |
|---|---|
| Base | `683103dd2eb2d71dda4dc09155c0a7ba9a1a0b0b`, the main commit `docs(spec): make benchmark evidence replayable` |
| Head | `e673d76b947abfc84ccc43e35444a7af965c7d87`, `docs(spec): add T149 and link the confirmed field to it`: the T149 commits as they were before the rebase on the viewport and retry changes (#453, #454). That commit is not on main. Its production code is the same as in `perf(consumer): prepare the confirmed form off the main thread` on this branch |
| Server | `683103dd2eb2d71dda4dc09155c0a7ba9a1a0b0b` plus the loopback TLS patch, one build for both arms |
| Not measured | The rebased code, which has not run on a device |
| Device | Moto G6, Android 9 (API 28), 60 Hz, night mode on, USB power, battery 24.0 to 25.5 C |
| Build type | `currentRelease`, signed, not debuggable, speed-compiled on the device after every install. The sample trusts a temporary loopback certificate authority only, and cleartext is off |
| Transport | WSS to the loopback address of the host through `adb reverse`. One server build served both arms: base source plus a loopback TLS patch |
| Added code | Local patches only: a recorder, a release overlay activity and one hook set per arm. No product behavior, wire format, public API or threshold changed |

| APK of the paired run | SHA-256 |
|---|---|
| Base | `dfaf0932c4d6478ed1ad8c6f52702d349d824a2d3857d301ebbcb77dff911486` |
| Head | `7d98e82dc999517c254c5a47ff9e59ab9079bf2651a3b68159950fc53bede8b0` |
| Server files (112) | `7ebcb02504ce91e00fa00ab86f0d3622fc590783416757e4ff47fe37d2117576` |

The two APKs carry the same signing certificate, and the installed file hashes matched. The garbage collection run used new builds of the same two revisions with the same patches, and their hashes matched between the host and the phone.

### Plan

The paired run was ABBA per workload with the same fixtures and rates on both arms, a 10 second warmup and a 60 second window per leg. Leg labels are `<workload>-<arm>-<number>`: `base-1` and `base-4` are the scored base legs, `head-2` and `head-3` the scored head legs. A `control` leg has the recorder off and the trace on. A `plain` leg has both off, and exists for `rows-1000` only.

| Workload | Rate | Scored legs | Control legs | Plain legs |
|---|---|---|---|---|
| `rows-1000` | one ticker change per second | 2 base, 2 head | 1 base, 1 head | 1 base, 1 head |
| `nodes-1000` | one per second | 2 base, 2 head | 1 base, 1 head | none |
| `home-100` | one per 100 ms | 2 base, 2 head | 1 base, 1 head | none |

The garbage collection run was fixed before its first scored run: 20 runs of `nodes-1000` at one change per second, in the order ABBA BAAB ABBA BAAB ABBA (A is base, B is head), 10 second warmup, 60 second window, recorder on, no trace. A run is invalid only if the app stopped, the connection went more than 3 seconds without a new update, the recorder dropped events, or fewer than 55 updates were shown. No run was invalid, and none was dropped.

Decision rule on GC time, fixed before the first scored run. The difference of a block is the mean of its two head runs minus the mean of its two base runs, which gives five differences. The 95 percent interval is their mean plus or minus t(4) times their spread over the square root of five. Worse: the whole interval is above 0. Not worse: the interval includes 0 and its upper end is below 2 percent of the base mean. Unsettled: anything else. Welch's test on the 20 runs is the cross-check.

### Figures

Elapsed time is the clock time between two points, including waits and garbage collection pauses. Running time is only the time a thread was scheduled on a CPU. The two are never compared. An update is one change of the ticker, from the arrival of its frame to its display. The terms below are used as defined here:

| Figure | What it measures | Kind |
|---|---|---|
| Confirm | From the resume of the confirm, after its reports left, to the write of the shown state, on the main thread | Elapsed |
| Preparation | The build of the confirmed form. On base it runs inside the confirm on the main thread. On head it runs in the reconciler on the decoding thread, and a revision's figure is the sum of all its builds | Elapsed |
| Decode, reconcile and build | The decode of the frame, every reconcile attempt for the revision and the build, summed. On base the build is the one in the confirm, so the sum covers two threads. It leaves out transport and the wait for the previous revision | Elapsed |
| Frame total | The platform's total for one frame, from its vsync stamp to the end of its render, which includes time waiting behind an earlier frame. A vsync is the display's refresh tick, every 16.7 ms at 60 Hz, at which the next frame is scheduled | Elapsed |
| Updates shown per second | The revisions the screen showed inside the 60 second window, divided by its length. The report does not state the formula, so this is read from its name | Count |
| GC time | The app's garbage collections in the window, from the platform counters, whatever caused them | Elapsed |
| Heap peak | The largest of the samples taken every 500 ms in the window | Memory |
| p50 and p95 | The median and the 95th percentile over the revisions of one leg. A cell is the mean of the two scored legs of an arm | Statistic |

Population. Confirm and preparation use the revisions that lie fully inside the window of the two scored legs of an arm: 59 or 60 per leg on `rows-1000` and `nodes-1000`, and 554 to 566 on `home-100`. Left out are warmup and the 0 to 2 revisions per leg that were cut at the start or finished after the end. Control and plain legs have no recorder events. The recorder counted pending frames, reports, confirms and shown acknowledgements, and the four counts are equal within each scored leg. It did not count pending documents.

### Confirm and preparation

Scored legs, p50 and p95 in ms.

| Figure | `rows-1000` base | `rows-1000` head | `nodes-1000` base | `nodes-1000` head | `home-100` base | `home-100` head |
|---|---|---|---|---|---|---|
| Confirm, main thread | 16.8 / 24.7 | 0.05 / 0.27 | 36.2 / 42.5 | 0.07 / 0.16 | 0.58 / 1.14 | 0.09 / 0.24 |
| Preparation on the main thread, p50 | 16.7 | 0 | 36.1 | 0 | 0.46 | 0 |
| Preparation off the main thread | 0 | 11.0 / 17.9 | 0 | 25.0 / 38.7 | 0 | 0.20 / 0.31 |

On head the confirm is under 0.1 ms at p50 on `rows-1000` and `nodes-1000`, where it is 16.8 and 36.2 ms on base. The preparation moved to the decoding thread and costs 11.0 and 25.0 ms there at p50.

Updates shown per second and peak heap, scored legs. Population: the two scored legs of each arm, in the window, as for the table above; a cell is the mean of the two legs.

| Figure | `rows-1000` base | `rows-1000` head | `nodes-1000` base | `nodes-1000` head | `home-100` base | `home-100` head |
|---|---|---|---|---|---|---|
| Updates shown per second | 0.99 | 0.98 | 0.98 | 0.98 | 9.33 | 9.42 |
| Heap peak (MB) | 50.2 | 48.7 | 89.0 | 89.6 | 9.5 | 9.7 |

### Frames over 33 ms

Population: every frame the platform reported inside the window of the `rows-1000` legs, counts per leg. A frame reported after the window closed is not counted.

| Leg kind | Base | Head |
|---|---|---|
| Scored (`base-1`, `base-4` and `head-2`, `head-3`) | 87, 91 | 119, 120 |
| Control | 88 | 112 |
| Plain | 92 | 105 |

The count rose on head in every pair. On `nodes-1000` it is 136 on base and 137 on head, and on `home-100` it is 0.5 and 0 (mean of the two scored legs).

Measured, on the scored and control `rows-1000` legs:

- Every update has four frames on both arms, plain legs included: 240 frames for 60 updates on each leg, and 236 for 59 on the plain base leg. So no frame was split in two. The third frame is over 33 ms on every update on both arms. Only the fourth frame changes its count.
- The fourth frame runs little: its `doFrame`, the main thread's callback that does one frame's work, takes 3.5 to 3.8 ms.
- For the updates where no garbage collection overlaps the third frame, the confirm on `base-1` takes about 12 ms and ends as the third frame starts its `doFrame`. On `head-2` and `head-3` it takes about 0.05 ms and ends before the vsync of the third frame. These are the legs whose trace clock was verified.
- No decode, reconcile or build span on head overlaps a recorded frame, so the build does not run during a frame.
- Garbage collection pauses did not change: 720 per traced leg, 0.7 ms at most, none blocking, on both arms.

Inferred, not shown by any capture:

- The total of the fourth frame is mostly a wait of 26 to 33 ms inside the third frame's `doFrame`. The recorder has no delay column, so this is the total minus the time spent in the frame, not a measurement.
- The shorter confirm lets the third frame start sooner. That gives the fourth frame an earlier vsync stamp, so it crosses 33 ms more often. Android 9 emits no application trace sections for a non-debuggable app, so the trace does not record when the fourth frame was requested.
- The extra counted frames are the same work seen from an earlier stamp, not more work. The elapsed time from the start of the decode to the end of the fourth frame is level on the two arms, which is consistent with this: its p50 is 383.2 and 394.1 ms on `base-1` and `base-4`, and 387.5 and 389.1 ms on `head-2` and `head-3`.

### GC and heap

Population: all 20 runs of `nodes-1000` at one change per second, 59 revisions shown in each. Interval and decision rule are in the plan.

| Figure | Base mean | Head mean | Head minus base | 95 percent interval | In percent of base |
|---|---|---|---|---|---|
| GC time (ms) | 24778.6 | 24694.8 | -83.8 | -436.9 to +269.3 | -0.34 (-1.76 to +1.09) |
| Peak heap (MB) | 90.94 | 90.28 | -0.66 | -2.86 to +1.53 | -0.73 (-3.14 to +1.68) |
| Median per update of decode, reconcile and build (ms) | 606.2 | 605.9 | -0.3 | -41.9 to +41.4 | -0.05 (-6.92 to +6.82) |

The decision is not worse: the interval of GC time includes 0, and its upper end is below the 2 percent limit of 495.6 ms. Welch's test on the 20 runs agrees, from -381.7 to +214.1 ms with p = 0.55. GC count was 45.2 on base and 45.0 on head, and no collection blocked. The block differences were -477, +81.5, +108, +162.5 and -294 ms. The median of decode, reconcile and build sits near 575 or near 655 ms in both arms, and the cause was not investigated.

The paired run, with two scored legs per arm, had shown GC time higher on head on all three workloads: +375 ms on `nodes-1000`, +435 ms on `rows-1000` and +42 ms on `home-100`. Only `nodes-1000` was repeated, and its 20 runs put that +375 ms above the upper end of the interval. GC time on `rows-1000` and `home-100` stays unsettled. The 20 runs say nothing about frames or other rates.

### Commands

The effects are those the QA reports state. The build logs are not in the repository, so the effects of the build commands were not checked against them. Replace `<serial>` with the test device's serial and `<package>` with the package id of the arm; each arm has its own id so the two never replace each other.

| Command | Effect |
|---|---|
| `git clone --no-checkout`, `git checkout <commit>` and `git apply <patches>` in a scratch clone per arm | A clean tree with the arm's revision and local patches. The head clone starts at the base commit and applies `00-t149-source.patch` of the [replay bundle](#replay-bundle), whose tree is `9f2f4ff821f48c4729a039b1d4de25a0f9f1d1e3`, the tree of `e673d76b`. The garbage collection run also set the app id suffix in `samples/app/build.gradle.kts` with `sed` |
| `./gradlew -p samples/app assembleCurrentRelease -PssrComposeSampleServer=wss://127.0.0.1:8792 --no-daemon` | The unsigned release APK of the arm, pointing at the loopback address |
| `./gradlew -p <server clone> :producer-text-layoutlib:publish --no-daemon` | The handoff of the paired run says the publish went only to the local `sample` repository. Whether the sample server's text engine came from that publish or from the included repository build was not checked |
| `./gradlew -p samples/server installDist --no-daemon` | The sample server distribution that both arms used |
| `sha256sum` or `shasum -a 256`, then `zipalign` and `apksigner` with a temporary key | Recorded each hash, signed each APK and verified the signature |
| `adb -s <serial> reverse tcp:8792 tcp:8792` | Made the loopback server reachable from the phone |
| `adb -s <serial> install -r <apk>` then `adb -s <serial> shell cmd package compile -m speed -f <package>` | Installed the arm and speed-compiled it |
| `adb -s <serial> shell atrace --async_start -b 12288 -a <package> view dalvik sched freq` | Started the system trace of a scored or control leg |
| `adb -s <serial> shell am start -W -S -n <package>/dev.tonholo.ssrcompose.samples.app.T149Activity --es screen rows-1000 --es label rows-1000-base-1 --ei warmupSeconds 10 --ei measureSeconds 60 --ez record true` | Ran one leg and wrote its `.meta`, `.events`, `.frames` and `.ticks` files in the app's external files folder. A control leg uses `--ez record false`, and the garbage collection runs use `--es screen nodes-1000` with no trace |
| `adb -s <serial> shell atrace --async_stop -o <remote file>`, then `adb -s <serial> pull` | Stopped the trace and copied it and the leg's files to the host |
| `adb -s <serial> logcat -d -s AndroidRuntime:E ActivityManager:E T149Run:I` | Looked for crash and ANR lines. None was found |
| `python3 <tools>/analyze.py <logs folder> --trace-processor <path>` | Read the legs and wrote a per-leg analysis. Every leg came out `OK`; the report marks the run `INCOMPLETE` for the reasons below |
| `python3 <tools>/gc_stats.py score <logs folder>` | Scored the 20 runs and ran Welch's test. Its self-test on made-up data reproduced the known figures before the scored runs |

Before each leg, `accessibility_enabled` was read and had to be 0, and night mode, battery and `top` were recorded. Do not run `android layout`, which turns accessibility on for a moment, and do not capture the screen during a scored leg.

### Inputs that are not in the repository

<a id="replay-bundle"></a>Download the [T149 source-only replay bundle](fixtures/ssr-compose-t149-replay-683103dd.zip) (SHA-256 `9d7b48e848135845e790ecc18a61b961cfa44888a80e78ef9b864276396f46e3`, 85,932 bytes). It holds the source patch of the measured head against the base commit, the five local patches, the analyzer, the scorer, the server, key, signing and leg scripts, the files of the declined-update run (patch 06 and its tools), and a README with the steps. It holds no key, certificate, trace, raw log, APK or device serial. Its steps were followed in a fresh clone with new throwaway keys, which built both release APKs and the server, and the keys were deleted. They were not run on a device again, and `leg.py` is not the script of the paired run (its README says how it differs).

A rerun still needs:

- The trace processor at version 55.3, and a phone.
- A temporary certificate authority, a server key and a signing key, made by the bundle's key script and deleted after the runs. New keys give different APK hashes.
- The raw legs, traces and per-leg analysis files of the measured runs, which are in an ignored folder of the host and not in the repository.

### Declined updates

The scored windows above had no declined updates, so a second paired run measured them. On a screen where every update is declined, head builds the confirmed form off the main thread for a frame the consumer then throws away, and base builds nothing.

| Item | Value |
|---|---|
| Base | main `3c9e1204d88198b2bfa4852379fa56f7571329a5`, no T149, with patches 01, 02 and 03 |
| Head | The production code of this branch, tip `6c630239132081cbddac7f868a593e4038afef46` when the run was built. The docs commits were rewritten after that, so the tip hash changed; the production code is the commit `perf(consumer): prepare the confirmed form off the main thread` (`d6d1f652`) and is identical, with patches 01, 02 and 04 |
| Server | `3c9e1204d88198b2bfa4852379fa56f7571329a5` with patches 05 and 06, one build for both arms |
| Workload | `nodes-decline-3000`: 1,000 nodes (100 components) and one update every 3 s. The first ticker takes counts of 2 to 9 digits and back, so its text changes size on every update. The consumer declines each pending frame because its measured size differs from the one in the document, and the producer sends a correction. A host test (`DeclinedUpdateContractTest`) checks that each update is declined once and followed by one correction |
| Device | Moto G6, Android 9, night mode on, accessibility off, USB power, `currentRelease` apps with separate application ids, speed-compiled. The server ran on another machine and its port was forwarded to the host of the phone, then to the phone with `adb reverse`; the same path served both arms |
| Plan, fixed before the run | 16 runs in 4 blocks of 4 (ABBA BAAB ABBA BAAB), a 15 s warmup and a 180 s window (60 updates) each, recorder on, no trace. A run is invalid when the app did not finish or crashed, the connection was lost for more than 6 s, the recorder dropped events, fewer than 50 updates were declined or shown, more than 1 pending document was alive, or it was not the planned arm and screen. An invalid run is repeated once. There is no pass limit; each figure is compared with an interval |
| Runs | All 16 slots hold a valid run. `d04-base` was invalid (a port forward stopped for a tool time limit and the connection dropped for 8.2 s) and its repeat `d04r-base` was valid. A smoke run before it declined and showed 60 updates on each arm. A first attempt at one update per second was not scored: each update then took about 1.5 s, so updates overlapped and there was about 24 s of garbage collection per 60 s |

Each value is the mean of 8 valid runs, one value per 180 s window. Corrected time is the time from the start of the decode of the declined frame to the moment its correction was shown, so it is end to end and not main thread time. A decline is paired only with a shown correction: exactly revision n + 1, when it was shown (a missing n + 1 is unmatched), timed at its publish if it was not pending, or at the end of its confirm if it arrived pending. The first scoring paired the next revision once it had a publish time, which could include a pending or unshown frame; the analyzer was fixed, then fixed again to use exactly revision n + 1, and the 16 runs were scored again from the raw legs each time. Every decline had a shown correction at revision n + 1, and every correction arrived not pending, so the rescorings changed no figure. An off-main build dropped is a build of the confirmed form that ran and was never published. The frame counts were counted from the frame log, which reports about 240 frames per window.

| Figure | Base | Head |
|---|---|---|
| Declined updates | 59.9 | 60 |
| Declines paired with a shown correction | 479 of 479 (8 runs) | 480 of 480 (8 runs) |
| Corrected time, median per update (ms) | 1548.6 | 1584.3 |
| Corrected time, 95th percentile per update (ms) | 1783.3 | 1848.8 |
| Frames over 33 ms (of about 240) | 156.4 | 161.1 |
| Garbage collection time (ms, of 180,000) | 52,368 | 53,967 |
| Garbage collections | 94.0 | 98.4 |
| Java heap peak (MB) | 87.7 | 87.8 |
| Off-main builds dropped | 0 | 60 in every run |
| Time in those builds (ms) | 0 | 1,791 |
| Pending documents alive at once, recorder drops | 1, 0 | 1, 0 |

Head minus base, with 95 percent intervals. The paired interval is on the 4 block differences (3 degrees of freedom); Welch's is over the 8 runs of each arm.

| Figure | Paired | Welch |
|---|---|---|
| Corrected time, median (ms) | +35.7 (-21.3 to +92.7) | +35.7 (-4.1 to +75.5) |
| Corrected time, 95th percentile (ms) | +65.6 (+0.007 to +131.1) | +65.6 (-22.7 to +153.9) |
| Frames over 33 ms | +4.8 (-1.6 to +11.1) | +4.8 (-1.7 to +11.2) |
| Garbage collection time (ms) | +1,599 (-1,839 to +5,038) | +1,599 (-1,402 to +4,600) |
| Garbage collections | +4.4 (-1.7 to +10.4) | +4.4 (-1.5 to +10.3) |
| Java heap peak (MB) | +0.13 (-2.0 to +2.3) | +0.13 (-1.6 to +1.9) |
| Time in dropped builds (ms) | +1,791 (+1,612 to +1,970) | +1,791 (+1,681 to +1,901) |

Head is not clearly worse on a declined update, and it probably costs a little. Every interval includes 0 except the time in dropped builds, which is the cost by design (about 30 ms of background work per update for a form that is never used), and the paired interval of the 95th percentile, which starts at +0.007 ms while Welch's interval for the same figure includes 0. All the timing estimates lean the same way, a correction about 36 ms (2 percent) later at the median and about 66 ms (4 percent) later at the tail, so the cost is likely small and real, and the intervals leave room for it to be 0. Garbage collection used about 29 percent of the window on both arms, which the declined workload and this phone make heavy. The run has no pass limit to compare against, so it reports the cost and does not name a verdict.

Not measured here: confirmed updates (the gain this cost is traded for), another phone, and a server on the same machine as the phone's host. Main thread time per update was not recorded, so the corrected time includes waiting for the decoding thread. Even at one update every 3 s, a correction took about 1.5 s; the run does not explain why, and base shows it too. The replay steps are in the [bundle](#replay-bundle), in its section "Declined-update run". The legs are run with the installed application ids and the longer warmup and window, `<serial>` being the test device's serial:

```sh
ANDROID_SERIAL=<serial> T149_PACKAGE_BASE=dev.tonholo.ssrcompose.samples.app.t149base T149_PACKAGE_HEAD=dev.tonholo.ssrcompose.samples.app.t149head \
  T149_WARMUP_SECONDS=15 T149_MEASURE_SECONDS=180 python3 <S>/tools/leg.py --screen nodes-decline-3000 d01-base d02-head d03-head d04-base d05-head d06-base d07-base d08-head d09-base d10-head d11-head d12-base d13-head d14-base d15-base d16-head
```

### Not measured and limits

- The cost of a declined or superseded update inside the scored windows above. Every scored leg recorded 0 declined, superseded, retried and discarded revisions; the next section measures declined updates in a run of its own. Outside the windows, at startup, each leg declined 2 to 4 revisions, and head's builds for them took 0.13 to 37.3 ms each depending on the screen. Those are not scored.
- What the paired run recorded and this section leaves out: frames over 16.7 ms, frame p50 and p95, main thread running time per update, end heap and GC count. GC time and heap are given for the 20 runs instead.
- The number of pending documents. Pending frames were counted, and at most 1 frame was waiting at any time.
- Visual parity was checked on `rows-1000` and `home-100` and matched apart from the ticker value and the clock. `nodes-1000` was not captured.
- The paired run is `INCOMPLETE` by its own rules. Three scored legs have an unverified trace clock: `rows-1000-base-4` (sync marks 2.078 ms apart, limit 2 ms), `nodes-1000-head-2` (the first head leg, no sync mark) and `home-100-base-1` (2.319 ms apart). Trace figures use only the other legs. Host load at the start of a leg went from 3 to 194 and was higher in both base blocks than in most of the head block. The Google app used 68 percent of the CPU when the `home-100` base control started, and `system_server` 68 percent when the `rows-1000` head control started.
- One device, one Android version and three workloads at fixed rates. The one second tickers are not the 16 ms upper rate of the spec and not SC-017's single row case.

## SC-020 release checkpoint, Moto G6

On December 20, 2026 UTC, the Moto G6 (Android 9, API 28, 60 Hz) ran
`rows-1000` from main `683103dd2eb2d71dda4dc09155c0a7ba9a1a0b0b`, with
the ticker above the rows changing each second. QA built `currentRelease` with a local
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

## T150 release checkpoint, Moto G6

Paired check of [T150](design/T150-stable-layout.md#stable-layout-when-nothing-moves-t150-343) on the Moto G6 (Android 9, night mode on, USB power), result GO. Base is main `3c9e1204`, head is `3a21616d` (PR #464 on top of it), both built as signed, speed-compiled `currentRelease` apps, non-minified in both arms, against one server build. Traces are 60 s windows after a 10 s warmup.

Builds. Base APK SHA-256 `5fc66d869045bda6befbddd37f662ca337dcc97011ecacd567a51caf98614a8a`, head APK SHA-256 `d3b2c95347bf06ed74b3c5d2f4e4a4a6586d59027805f1c89829a52464bf43eb`, both signed with a temporary key. Server revision `cb132eee5043be1d3b2cb3ba8146307429ad805e`, which is main plus the #462 screen (now merged), one build for both arms. The T149 harness patches 01 to 03 (recorder, app overlay, session hooks) and 05 (server loopback TLS) were applied unchanged to both arms; they are the bundle from #463. Twelve scored legs ran in ABBA blocks: two legs per arm for each of `single-row-1000`, `rows-1000` and `home-100`. An update runs from the start of one revision's decode to the next; main-thread time is the Running time of the main thread in that span, and `measureAndLayout` is the self time of its slices.

| Workload | Figure | Base | Head | Head minus base |
|---|---|---|---|---|
| `single-row-1000` | `measureAndLayout` per update, mean (ms) | 19.2 | 0.28 | -18.9 |
| `single-row-1000` | main thread per update, median (ms) | 45.0 | 27.4 | -17.4 (Welch -34.4 to -0.5, bootstrap -18.2 to -16.6) |
| `rows-1000` | main thread per update, median (ms) | 110.9 | 99.9 | not worse; inside the 14.1 ms spread of the two base legs |
| `home-100` | main thread per update, median (ms) | 39.0 | 38.3 | equal; inside the 0.7 ms spread of the two base legs |

- Every revision was acknowledged with `shown = true` on all 13 legs (received, shown and acknowledged are equal), at most one frame waited, the longest gap between two updates was 1.18 s, and there was no crash, no ANR and no recorder drop. The screenshots of the base and the head are the same on all three screens, except for the changing values.
- On the head, the largest single `measureAndLayout` update on `single-row-1000` is 0.55 ms by self time (1.44 ms counting everything nested in the slice), against the 5 ms reject line.
- What is left in a head `single-row-1000` update is mostly recompose (11.3 ms), draw (6.4 ms) and time outside any slice (5.7 ms).

Limits:

- Each arm has two legs per workload, so the Welch intervals are wide; the effect on `single-row-1000` is larger than the spread, the other two workloads are not decided by the intervals alone.
- `rows-1000` has a gain of about 11 to 16 ms on the median that the 14.1 ms leg spread cannot separate; the 95th percentile and the layout time are lower on the head in both head legs.
- `home-100` ran at about 5.5 updates per second, not the 10 its name suggests. The cause was not found. Both arms got the same range.
- The sample server ran on another machine behind a tunnel, unlike the earlier single-row run, the same for both arms; one `home-100` trace clock was lost and that leg was repeated.
- SC-017 is still not met: the median of 27 ms per update is far above its 8 ms target. T145 keeps SC-017.

## T152 release checkpoint, Moto G6

Paired check of [T152](design/T152-short-child-loop.md#a-short-child-loop-t152-343) on the Moto G6 (Android 9, night mode on, USB power), run on 2026-12-22. One accept limit is missed by 0.25 ms, the other limits are met, and no reject condition fired, so the design leaves the decision to the owner. The owner accepted the result on 2026-12-22. Base is main `411afd4e`, head is `3a6fc9f2` (PR #468 on top of it; later versions keep its consumer code, but their `main` also has a change of the JSON decoder in `2107c848`, which this pair does not hold), both signed, speed-compiled `currentRelease` apps, non-minified, against one server build (`cb132eee`).

Builds. Base APK SHA-256 `5770376e5a94611c0501c6723bb531f5693cd0a5c6e85d1249ce25c5a4af9552`, head APK SHA-256 `2ef45d67c043c976aa23e84a6acb2c58d592ad014323d10bb13db34c5e8b9c0a`, one temporary signing key. The plan was fixed before the first scored run. Traces are 60 s windows after a 10 s warmup, three runs per arm and workload in the order base, head, head, base, base, head, and all 18 trace clocks verified. The scroll is 80 swipes down and 80 up in one 360 s window, untraced, with three runs per arm in the same order and its own plan, fixed before its first run. Its figure is the share of frames over 33 ms from the first swipe down to the end of the last swipe up. An update runs from the start of one revision's decode to the next; main-thread time is the Running time of the main thread in that span, and recompose is the self time of `Compose:recompose`.

| Workload | Figure | Base | Head | Head minus base | Accept limit |
|---|---|---|---|---|---|
| `single-row-1000` | recompose per update, mean (ms) | 11.37 | 5.75 | -5.62 | at least 5 lower: met |
| `single-row-1000` | main thread per update, median (ms) | 27.53 | 22.78 | -4.75 | at least 5 lower: missed by 0.25 |
| `single-row-1000` | main thread per update, 95th percentile (ms) | 28.49 | 23.99 | -4.50 | none |
| `rows-1000` | main thread per update, mean of run medians (ms) | 71.39 | 63.71 | -7.68 | no worse than the base spread of 4.30: met |
| `home-100` | main thread per update, mean of run medians (ms) | 39.04 | 38.14 | -0.89 | no worse than the base spread of 0.78: met |
| scroll of `rows-1000`, down and up | frames over 33 ms, mean of runs | 17.32 % | 17.02 % | -0.29 points | no worse than the base spread of 1.98 points: met |

- On the three traced workloads every revision was acknowledged with `shown = true` after its new text was measured, and at most one frame waited. The scroll runs record no revisions. There was no crash and no ANR, and the screenshots differ only in the changing numbers.
- On `single-row-1000` recompose falls by 5.62 ms, but the whole update by 4.75 ms, mostly because time outside every trace slice rose from 5.75 to 6.67 ms per update. On `rows-1000` it rose from 22.42 to 25.43 ms, and on `home-100` it did not rise (12.07 and 11.90 ms). The cause was not looked for. The design assumes that the 2,000 reference checks in `update` cost well under 1 ms, and this check does not prove or rule that out.
- In the scroll, native heap and the number of Views show no gap between the arms. Total PSS is 6.3 MB higher on the head at the bottom of the list (117.1 against 110.9 MB, base spread 5.2 MB) and 6.2 MB higher after 30 s idle (base spread 14.4 MB), and 2.0 MB lower back at the top. The T152 design sets no memory limit, and runs of one app differ by about as much, so this check does not tell whether the gap at the bottom is real.

Limits:

- The scroll runs are noisy. The base runs are 17.04, 16.46 and 18.44 %, and the head runs 16.72, 15.42 and 18.94 %, so the check shows no rise beyond the spread and not an improvement. On the way down alone the head is 0.67 points lower, and on the way up 0.19 points higher. The last head run took 123 s for the way up, against 109 to 110 s in the other five, and the cause is not known.
- This scroll check replaces a first one of two runs per arm, whose window closed before the swipes up finished in all four runs. That one gave 22.31 % on the base and 22.85 % on the head, with the base runs 5.00 points apart. On its swipes down alone the head was 2.25 points higher against a base spread of 1.35 points, which the three runs per arm do not repeat. The levels of the two checks do not compare.
- Single frames of 501 to 553 ms show up in both arms: in all three base runs of this scroll check, before or after the swipes, and in one head run of the first check, in the pause at the bottom. They fall where the memory readings are taken. The runs were untraced and the cause is not known.
- No workload adds, removes or moves a row, so keeping state is checked by the JVM tests and not on the phone.
- SC-017 is still not met: 22.78 ms at the median and 23.99 ms at the 95th percentile per update, against 8 ms and 16 ms. T145 keeps SC-017.

## T151 pooled row layers, Moto G6

Paired check of [T151](design/T151-pooled-row-layers.md#pooled-layers-for-scroll-rows-t151-343) on the Moto G6 (Android 9, night mode on, USB power), run in two parts on 2026-12-22. Every accept limit is met and no reject condition fired. Base is `3a6fc9f2` (T150 and T152, no row layers). Both apps are signed, speed-compiled `currentRelease` apps, non-minified, against one server build (`cb132eee`).

- The update workloads ran with head `1f8be0e1`, the pooled layers of PR #466 before the new [search for near rows](design/T141-placing-near-the-viewport.md). They were not repeated. The search runs only when a scroll places its rows, so not in an update that changes no box, and these three workloads change none.
- The scroll ran with that search: `1f8be0e1` with `PlacedNodes.kt`, `ReconcileResultAssembly.kt`, `ScrollIndex.kt` and `ScrollWindow.kt` of `ad471fac`. The scroll was not repeated after that commit, and three later changes to how rows are placed are not in these figures:
  - a lookahead pass uses no layers;
  - a pass that only computes alignment lines leaves the pool as it is, and places each row in the layer it already holds;
  - a pass that draws empties the layers no row took. A scroll does this in each pass where more rows leave the band than enter it.

APK SHA-256: base `2ef45d67c043c976aa23e84a6acb2c58d592ad014323d10bb13db34c5e8b9c0a`, head of the update workloads `714def7b73f144c46e885d6fba537129aef27cb537175b8ad1d3f56e10676968`, head of the scroll `488148b7ee59118933a26cbe449c1aa6f9755d8d7f4c2e8184db72244ec6cdee`, one temporary signing key. The plan was fixed before the first scored run. Traces are 60 s windows after a 10 s warmup, three runs per arm and workload in the order base, head, head, base, base, head, and all 18 trace clocks verified. The scroll is 80 swipes down and 80 up on `rows-1000`, untraced, five runs per arm in the order base, head, head, base, base, head, head, base, base, head, and both directions fit in the window of every run. An update runs from the start of one revision's decode to the next; main-thread time is the Running time of the main thread in that span. Draw time is the Running time of the main thread in the `AndroidOwner:draw` slice, without its child slices.

| Workload | Figure | Base | Head | Head minus base | Accept limit |
|---|---|---|---|---|---|
| `single-row-1000` | draw time per update, mean of run medians (ms) | 6.10 | 1.17 | -4.93 | at least 4 lower: met |
| `single-row-1000` | main thread per update, median (ms) | 22.88 | 17.99 | -4.88 | at least 3 lower: met |
| `single-row-1000` | main thread per update, 95th percentile (ms) | 23.93 | 19.33 | -4.60 | none |
| `single-row-1000` | recompose per update, mean (ms) | 5.78 | 5.89 | +0.12 | none |
| `rows-1000` | main thread per update, mean of run medians (ms) | 61.93 | 64.37 | +2.43 | no worse than the base spread of 3.79: met |
| `home-100` | main thread per update, mean of run medians (ms) | 38.31 | 39.17 | +0.86 | no worse than the base spread of 0.98: met |
| scroll, back at the top | total PSS (MB) | 115.55 | 112.28 | -3.26 | at most 4 more: met |
| scroll, back at the top | native heap (MB) | 6.27 | 7.60 | +1.33 | at most 2 more: met |
| scroll, bottom and back at the top | Views | 13 | 172 | +159 | at most 200 on the head, the same at both points: met |
| scroll, both directions | frames over 33 ms | 17.70 % | 10.89 % | -6.81 points | no worse than the base spread of 2.78 points: met |

- The 95 % intervals of the scroll differences are -9.45 to +2.92 MB for PSS, +1.02 to +1.64 MB for native heap and -8.58 to -5.05 points for slow frames. The 95th percentile of the swipe frames is 47.08 ms on the base and 40.77 ms on the head, and the medians are 8.80 and 9.29 ms.
- The same scroll ran earlier that day with the head `1f8be0e1`, before the search: 19.06 % against 17.44 % slow frames, +3.27 MB PSS and +1.68 MB native heap. So the head's slow frames fell from 17.44 % to 10.89 % with only the search changed. In `rows-1000` a row is a text and a component with the same top, and the component ends first. Such a list is not in order for the code before the search, which then looked at every child each time it placed the rows, and twice with layers. That explains the direction of the change. No trace was taken to confirm its size.
- The first version of T151 ended the same scroll with 2,013 Views and 9.5 MB more PSS.
- On the three traced workloads every revision was acknowledged with `shown = true`, and at most one frame waited. The scroll runs record no revisions. There was no crash and no ANR, and the screenshots differ only in the changing numbers.

Limits:

- Three tries of the second scroll do not count, all on the head: the swipe tool failed once, and two finished runs started while one of the computers was over its load limit (8.75 against 6, and 31.6 against 12). They were set aside for that load alone and repeated. With the two finished runs in place of their repeats every limit is still met, with 9.73 % slow frames, -3.96 MB PSS and +1.45 MB native heap.
- On `home-100` every head run is a little above every base run. The limit is met by 0.12 ms, and the 95 % interval of the difference is -0.20 to +1.91 ms. The cause was not looked for.
- The `rows-1000` medians move a lot between the head runs (58.1 to 74.6 ms), and another project was building on the computer that drove the phone, so that line cannot show a small change.
- No workload adds, removes or moves a row, and no screen has a scroll inside a scroll. The JVM tests check those.
- SC-017 is still not met: 17.99 ms at the median and 19.33 ms at the 95th percentile per update, against 8 ms and 16 ms. T145 keeps SC-017.

## First screen while the server keeps changing it, Moto G6 (#546)

On 2026-12-23 two apps opened the same screens on the Moto G6 (Android 9) over real Wi-Fi: one from `a451f6f3`, before the app measured every new component of a pending screen, and one from `16b86dee`, with it. Both were the `bench` build of the sample, signed with a debug key and not debuggable. The sample server ran on a Mac on the same network. The phone was idle and on USB power, and the order of the two apps changed from round to round. The time runs from the start of the connection to the end of the first frame that draws the screen.

| Screen | Changes per second | Before (ms) | After (ms) |
|---|---|---|---|
| `home-100` | 10 | 4,050 to 7,984 (7 openings) | 1,094 to 1,306 (7 openings) |
| `home-1000` | 1 | 949 to 2,099 (10 openings) | 978 to 1,031 (9 openings), 4,607 (1 opening) |
| `rows-100`, 1,000 rows and a changing component on top | 10 | not shown in 80 s (1 opening) | 10,240 to 10,514 (3 openings) |
| `single-row-100`, one of 1,000 rows changes | 10 | 8,694 and 9,080 | 8,766 and 9,423 |

- The small screen that changes ten times per second now opens as fast as the one that changes once per second.
- On `home-100` the time from a change to its draw stays the same: 46.4 and 46.9 ms at the median before, 48.5 and 46.5 ms after, in runs of 30 s.
- The opening of 4,607 ms did not come again in eight more openings. The Wi-Fi can stop for seconds: in one of those, the messages of the phone reached the server 2.7 s late. That is the likely reason, not a proven one.

The 1,000 rows still need about ten seconds. That is the first measuring of 1,000 app components, which this change does not touch.

A second check compared the main thread time of one update, on top of the two changes of #343 (`5e52773b` against `5c277194`). The app was built with R8, the server ran over USB, and each side had three runs of 40 s. The time counts from the decoding of one document to the decoding of the next.

| Screen | Updates counted | Before, median / 95th percentile (ms) | After, median / 95th percentile (ms) |
|---|---|---|---|
| `single-row-1000`, one of 1,000 rows changes | 111 / 111 | 10.18 / 13.12 | 10.21 / 13.56 |
| `rows-1000`, a component above 1,000 rows changes (one run) | 37 / 37 | 23.16 / 31.64 | 23.46 / 32.51 |

The median stays the same. The 95th percentile of the three runs of `single-row-1000` was 13.1, 13.1 and 13.3 ms before, and 13.5, 13.6 and 13.8 ms after, so a small cost there is possible.

## Pending document measured on arrival, Moto G6 (#346)

Paired check of [measuring a pending document when it arrives](design/R20-measuring-on-arrival.md) on the Moto G6 (Android 9, USB power), run on 2026-12-22. Base is `190bc9e3`, without the change, and head is `64428b11`, with it. The figures are of `64428b11`; no later version was timed. All 119 scored updates of the head were decided on arrival. Both are signed, speed-compiled `currentRelease` apps, non-minified and not debuggable, with the recorder on and no trace, against one server build on another machine behind a tunnel. Base APK SHA-256 `da8c31a60a43e3a8a60dcda7ef26c5cf8a36ee0b96d05b1767bbd6eaa88a42e2`, head APK SHA-256 `491682a4c6a8b2def38c2fe5052c60ed67550e5665d18c1be616ccaef04ba074`.

The update runs are two windows of 60 s per app on `home-1000`, which changes once per second, after 5 s of warmup. The first screens are five cold starts per app and screen. Apply is the moment the decoded document is handed to the screen, and draw is its first draw.

| Screen | Figure | Base | Head |
|---|---|---|---|
| `home-1000` | apply to draw, median (ms) | 52.7 | 24.9 |
| `home-1000` | apply to draw, lowest to highest (ms) | 40.2 to 64.5 | 12.0 to 32.2 |
| `home-1000` | updates drawn in frame 1 / 2 / 3 / 4 after the apply | 0 / 3 / 103 / 14 | 115 / 4 / 0 / 0 |
| `home-1000` | first screen, first apply to first draw, median (ms) | 235.6 | 214.8 |
| `rows-1000` | first screen, first apply to first draw, median (ms) | 3,888.9 | 3,735.2 |

- The head draws 115 of 119 updates (96.6 %) in the first frame after the apply. The two medians of one app differ by at most 0.5 ms.
- Every update in the windows was shown from one document, with no `shown = false`, no recorder drop and no crash.

Limits:

- The clock starts at the apply, not when the bytes arrive, so decoding, which ends about 3.5 ms before the apply in both apps, is not in these figures. This is not the SC-019 run: that one starts at the change on the server and needs real Wi-Fi.
- One more head run was not scored, because Bluetooth used 11.4 % of a core just before it. It drew 53 of 60 updates in the first frame, with a median of 25.0 ms. Two head cold starts were run again, one for the same reason and one because another command reached the phone during it. The median of the cold starts is the same with the first tries in their place.
- The first screens differ by up to 1.8 s between runs of one app on `rows-1000`, so the check shows no slowdown and not a gain.

## SC-019 at ten changes per second, Moto G6

On 2026-12-23 the small home screen ran on the Moto G6 (Android 9) over real Wi-Fi from main `6e1eb651`. The app was the `bench` build of the sample, signed with a debug key and not debuggable. The sample server ran on a Mac on the same network, without TLS and without `adb reverse`. The phone was idle and on USB power. The time runs from the change on the server to its draw on the phone, after correcting for the difference between the two clocks.

| Screen | Changes per second | Run | Documents received / shown | Change to draw, median (ms) | 95th percentile (ms) |
|---|---|---|---|---|---|
| `home-100` | 10 | 1 | 276 / 276 | 49.2 | 104.7 |
| `home-100` | 10 | 2 | 280 / 280 | 47.3 | 96.8 |
| `home-100` | 10 | 3 | 281 / 282 | 47.2 | 92.2 |
| `home-1000` | 1 | 1 | 58 / 58 | 213.8 | 465.9 |
| `home-1000` | 1 | 2 | 58 / 58 | 183.5 | 413.8 |
| `home-1000` | 1 | 3 | 59 / 60 | 186.6 | 303.1 |

The runs with ten changes per second lasted 30 s each, the others 60 s. A run can show one document more than it received, because the document from just before the window is drawn inside it.

SC-019 is met: the median is under 100 ms at ten changes per second. The owner decided on 2026-12-23 that this is the rate it counts.

The runs with one change per second are slower because the phone's Wi-Fi sleeps between two messages. A plain ping from the same Mac to the same phone shows it without any of our code: 115.0 ms at the median with one ping per second (25 pings), and 18.4 ms with ten per second (100 pings).

Not covered: a phone on battery, another Wi-Fi network, and a change that changes a size.

## Device checks of server screens

### Device checkpoint for story 1 (T148, #374)

Result: not accepted yet. The fixture and the server screen work on the emulator and the tablet, and the server's text update shows without reopening the screen on both. Scrolling is shown on the emulator only. On the emulator the last box, Section 20, is cut off at the bottom of the screen, so full content visibility is not passed. The accessibility criterion is still open, because no navigation with an accessibility service was recorded. T148 stays open.

Revision: `399508eb4efc13d2276c3ff93b7e58bd9044bffe` (origin/main). The fixture and the server screen came in with [#393](https://github.com/dev-tonholo/ssr-compose/pull/393), squash commit `aca2d35f` on main.

Devices:

- An Android 16 emulator (medium_phone image). It covered the fixture, the text and boxes, a scroll that showed Sections 9 to 20 with Section 20 cut off, and the live update.
- A Samsung SM-P615 tablet on Android 16 (API 36). UI Automator dumps of the sample window show server updates 3, 13, 15 and 19 while the app stayed open. The section positions did not change across those dumps. The swipe inputs sent to the tablet are not written down in the evidence folder, so why the list did not move is not known.
- A Moto G6. TalkBack was on for part of the run.

The evidence is in `.crew/qa-t148`, a local QA artifacts directory that is not part of the repository. The file names below are from that directory.

Criteria, from T148 and [quickstart step 1a](quickstart.md#1a-story-1-the-server-renders-a-screen):

| Criterion | State | Evidence |
|---|---|---|
| The `emptyCatalog` fixture and the matching `server-only` screen | Met | #393 is merged. The flavor opens `server-only` with empty bindings. |
| Server text and boxes show | Met on the emulator and the tablet | `story-1-after-wait.png` shows "Server update 9" and Sections 1 to 12 in bordered boxes. `p615-uia/dump-1.xml` has "Server update 3" and Sections 1 to 10. |
| Scroll to the remaining content, in order | Partly met on the emulator. Full content visibility not passed. | `story-1-scroll-1.png` shows Sections 9 to 20 in order, and Section 20 is cut off at the bottom edge of the 1080 by 2400 screenshot. `story-1-scroll-end.png` is the same frame as `story-1-scroll-1.png`, so the second scroll did not move the list. In `layout-flat.txt`, the Section 20 text is at [84,2295][305,2351]. With the fixture's 16 dp padding and 64 dp minimum box height, the box bottom is about 2421 px and the list content about 2463 px, which is 63 px below the 2400 px screen. That equals the height of the status bar window in `layout-top-a.txt`. This matches the Viewport limit in [docs/limitations.md](../../docs/limitations.md#viewport) (issue #340), and the fixture hits it because `MainActivity` applies `safeDrawingPadding()`. That is a likely cause, not something this run proved. On the tablet, `dump-3-scrolled.xml` and `dump-4-scrolled.xml` show Section 1 at the same bounds as `dump-1.xml`, [48,134][160,166], while the container reports scrollable true. The Moto G6 run did not capture a scroll. |
| The server's text update shows without reopening the screen | Met on the emulator and the tablet | The tablet dumps show updates 3, 13, 15 and 19 in one open activity. The emulator shows all four updates in its files: 2 in `story-1-first.png`, 9 in `story-1-after-wait.png`, 36 in `layout-top-a.txt` and 39 in `layout-top-b.txt`. |
| An accessibility service can read the text | Open | Quoted from [spec.md](spec.md), User Story 1, scenario 4: "When the user navigates it with an accessibility service, Then the service can read that text." See the next part. |

Two kinds of accessibility evidence were captured. Navigation with a service was not recorded.

- OS accessibility node evidence. This is what the accessibility tree gives a service. On the tablet, the UI Automator dumps list the server text as nodes. On the emulator, `layout-top-a.txt` lists "Server update 36", and `layout-flat.txt` lists Sections 8 to 20. This shows the text is in the tree. It does not show that a service moved onto it or read it.
- TalkBack on the Moto G6. TalkBack was on, and the screenshot `moto/talkback-on.png` shows the focus highlight on the server-rendered text "Server update 14". No navigation sequence was captured, and `talkback-focus-1.txt` lists the windows only, not the focused node. The speech logs at 19:34:05 and 19:34:10 do not identify that screenshot or the words spoken.
- TalkBack on the tablet. TalkBack was on in the accessibility dump. The focus highlight in `talkback-focus.png` is on the volume panel at the right edge, not on the server text. The audio logs do not establish whether any speech was audible.
- The emulator. No accessibility service was enabled or installed, so the emulator is not evidence for this criterion.

The secure settings read `accessibility_enabled` 0 before and after each run on the tablet and the Moto G6.

Commands and exit codes:

- Emulator, from the run report: `./gradlew ... :producer-text-layoutlib:publish` exit 0, `./gradlew -p samples/app ... assembleEmptyCatalogDebug` exit 0, `adb reverse tcp:8788 tcp:8788` exit 0, `android run ... --activity=dev.tonholo.ssrcompose.samples.app.MainActivity` exit 0, `android screen capture` exit 0, `android input tap 'text=Wait'` exit 0, which closed a "System UI isn't responding" dialog that covered the app on first launch (`story-1-first.png`) and did not return during the run, `android input scroll --dir=down` exit 0, `android layout --flat` exit 0, `adb logcat -d -s SsrSession:D` exit 0 with no lines, `settings get secure enabled_accessibility_services` exit 0 with `null`, and `pm query-services` exit 0 with no service found.
- Tablet and Moto G6: the evidence folder has no exit codes for their `adb`, `android` and `settings` commands. They were not run again for this record.
- The tablet and Moto G6 server logs record Gradle's `run` task failing with exit 143 (killed) after the server was stopped. The emulator's server log records no exit code.

Proposed disposition: keep T148 unchecked. Full content visibility is not passed, because Section 20 is cut off on the emulator. The owner needs to decide whether that cut-off is accepted under issue #340 or fixed first. The accessibility criterion needs evidence that an accessibility service navigated to the server text and read it, such as a focus sequence that lands on the text and the text the service reports for that node. Audio is not required. Tree dumps show that the text exists, but not that a service navigated to it.

#### Candidate TalkBack runs (#340 slice 1, 2026-12-19)

These runs are candidate evidence on [PR #453](https://github.com/dev-tonholo/ssr-compose/pull/453), a draft that is not merged, and they keep the run above as it was recorded. The T148 acceptance evidence is present on this candidate: focus order, the text of each focused node, and bounds that match the screenshots. T148 stays unchecked until a landed revision carries it. Both runs used the app and the server at `7808901686882f4976b8ce07bbf21822e5a15285`, on base `6a9c01d3`, with the `emptyCatalog` debug APK not rebuilt (SHA-256 `829021ab32025c3323960c6e2ab2f664d26c3e52ad3d4ec3dcb3578428d91f91`), on a Samsung SM-P615 with API 36, gesture navigation, dark theme and TalkBack 17.2.0.1032531236. TalkBack moved only with a temporary virtual touchscreen from the QA script `walk.py`, because `adb shell input swipe` and Alt+Right did not move focus. This departs from the project rule to use `android input` for gestures.

- First run: TalkBack focused the server text, then each box from Section 1 to Section 20 in order, and then the server text again, and the list scrolled on its own both ways. From TalkBack's focus outline, not a layout dump, Section 20's text top was 1056 px and its box bottom 1152 px, which is 1200 px minus the 48 px bottom inset. At each end of the list, one more swipe kept focus and moved the list 20 px, and the next wrapped to Section 11 at the end and Section 10 at the start. The wrap was not compared with main, so it is neither a defect nor cleared.
- Node text follow-up: a small standalone observer app, built with no Gradle and no repo sources (SHA-256 `5d0404babd592fd4ccb20c4845cd33f7410892013f28899d17e19cf51ad8da95`), read each accessibility focus event of the sample app through UiAutomation. It got 41 reports from one connection and 40 swipes: report 1 was the ticker, "Server update 6", at connect, reports 2 to 21 were Sections 1 to 20 from 20 next swipes, reports 22 to 40 were Sections 19 to 1 from 19 previous swipes, and report 41 was the ticker, "Server update 42", from one last previous swipe. Each swipe gave one event with its node focused, none skipped or repeated. The text is the focused node's own text, since each event's text list was empty. The event bounds match the focus outline in the screenshots, with Section 20 at [48,1076][175,1108] and the last ticker at [24,66][227,98].
- Limits: the text is what Android reports for the focused node, read by a second client, not TalkBack's own output. No TalkBack speech or audio was recorded, so audible speech is not shown. Report 1 has no paired screenshot, and the follow-up did not repeat the wrap at the ends. The accessibility stream was at volume 1 of 15, not muted, and was not verified silent. TalkBack was turned off after each run, `accessibility_enabled` read 0 before and after, and the secure settings were the same before and after the follow-up.

Receipts are under `.crew/340-slice1/qa/`. The first run is in `374-accessibility/`, with `09-walk-start.png`, `walk/forward-sheet.png`, `walk/forward-30.png` (Section 20 fully visible) and `walk/backward-sheet.png`. The follow-up is in `374-service-text/`, with `report.md`, `observer-output.txt`, `walk-forward.txt`, `walk-backward.txt`, `accessibility-state.txt`, `before-secure.txt`, `after-secure.txt`, `walk/forward-sheet.png`, `walk/backward-sheet.png`, `walk/forward-20.png` and `walk/backward-20.png`.

### #340 slice 1 device verification (PR #453)

This record is older evidence, taken on or before 2026-12-19, on head `7808901686882f4976b8ce07bbf21822e5a15285` over base `6a9c01d3628df9e9876a08bf02cb615314f74ea5`, before the [repair below](design/R20-first-open-viewport.md#340-slice-1-first-open-viewport-repair-pr-453), so it does not accept the repaired head. The viewport checks passed on all three devices. The raw full consumer device suite is NO-GO under the QA rules: 2 tests failed on each of two devices, and all four are baseline failures that also fail on the base, separate from the slice 1 regression assessment and not counted as passing. Code re-review round 2 passed on this head with no device run (`.crew/340-slice1/re-review/report.md`). This record does not say the PR is merged or fully checked.

Host counts on the head with `--rerun`, each with 0 failures and 0 skipped: `:consumer:jvmTest` 445, `:consumer:testAndroidHostTest` 418, `:contract-tests:jvmTest` 6 and `:contract-tests:testAndroidHostTest` 24. On the Moto G5 and the Pixel 7 Pro, `SsrScreenViewportDeviceTest` passed 1 of 1, and the full consumer device suite ran 96 with 94 passed, 2 failed and 0 skipped. `am instrument` exits 0 even with failures and writes no result XML, so the counts come from its output. Each failure reruns alone with `adb -s <serial> shell am instrument -w -r -e class <class>#<method> dev.tonholo.ssrcompose.consumer.test/androidx.test.runner.AndroidJUnitRunner`, and each failed the same way on the head and on the base:

| Device | Test | Issue | Failure |
|---|---|---|---|
| Moto G5 | `SsrScreenProblemTest`, failed read in a dialog | [#189](https://github.com/dev-tonholo/ssr-compose/issues/189) | line 183, expected true |
| Moto G5 | `SsrScreenProblemTest`, failed read in a popup | [#189](https://github.com/dev-tonholo/ssr-compose/issues/189) | line 198, expected 1, was 0 |
| Pixel 7 Pro | `ScrollAccessibilityTest`, a thousand rows | [#451](https://github.com/dev-tonholo/ssr-compose/issues/451) | rows 995 to 999 expected, 994 to 999 got |
| Pixel 7 Pro | `ScreenProblemMessageTest`, more space than the message | [#452](https://github.com/dev-tonholo/ssr-compose/issues/452) | 320.0 dp expected, 319.99997 dp got |

| Device | Model and API | Screen | Navigation | Top and bottom inset (px) | Theme |
|---|---|---|---|---|---|
| Moto G5 | API 27 | 1080 x 1920 | three-button | 72 and 144 | light |
| Pixel 7 Pro | API 37 | 1440 x 3120 | gesture | 144 and 71 | light |
| SM-P615 tablet | API 36 | 2000 x 1200, landscape | gesture | 42 and 48 | dark |

The sent viewport is read from `OpenScreen` through a local relay, `wire_relay.py`, into `wire.log`, because the sample server does not log it, and no source was edited to log it. Each cold start force-stops first, with no touch or rotation, and is timed until server text appears in a layout dump, so it includes dump time. Every cold start passed.

| Device, screen | Sent (dp) | Expected height from layout (px) | Cold launches | Time (s) |
|---|---|---|---|---|
| Moto G5, `server-only` | 360 x 568 | 1704 = 1776 - 72 | 5, plus 1 fresh install | 3.67 to 3.74 |
| Moto G5, `home` | 360 x 520 | 1560 = 1776 - 216 | 6, the first a fresh install | 3.94 to 4.17 |
| Pixel 7 Pro, `server-only` | 484.03 x 976.47 | 2905 = 3049 - 144 | 6, the first a fresh install | 1.51 to 3.28 |
| Pixel 7 Pro, `home` | 484.03 x 928.40 | 2762 = 3049 - 287 | 6, the first a fresh install | 1.51 to 1.59 |
| Tablet, `home`, dark | 1333.33 x 692 | 1038 = 1152 - 114 | 5, no fresh install | 3.17 to 4.56 |

Section 20 at the end of `server-only` sits above the bottom inset. On the Moto G5 the scroll bounds are [0,72][1080,1776] and the text top is 1584 px, the bottom of the bounds minus 64 dp. On the Pixel 7 Pro they are [0,144][1440,3049] and the text top is 2859 px, against an expected 2858.6 px. That check ran once per device, and per launch the sent size and the scroll bounds match in the saved cold dumps. On `home`, in light theme on both phones and in dark theme on the tablet, the switch row, the app panel and the ticker show, the last text sits above the bottom inset, and nothing needs scrolling.

Not run: accessibility service navigation on these devices, which has its own record above; live resize and keyboard growth, the accepted slice 1 limit; dark theme on the three-button device; `server-only` on the tablet; the contract-tests device tests; and any emulator. Two observations outside #340 were not compared with base: in dark theme the tablet sample keeps a light background, so the white status bar icons do not show (`live/tab-home-dark-cold5.png`), and the Moto G5 `home` panel title reads "From th..." (`live/g5-home-cold5.png`). A running `android layout` helper set `accessibility_enabled` to 1, so it was stopped, and the tablet and the Pixel read 0 afterwards. The Pixel's value before the run was not recorded.

Receipts are under `.crew/340-slice1/qa/`: `report.md`; `g5-viewport-test.txt` and `p7-viewport-test.txt`; `g5-suite.txt` and `p7-suite.txt`; `g5-rerun-head.txt`, `g5-rerun-base.txt`, `p7-rerun-head.txt` and `p7-rerun-base.txt`; `wire.log`; `server.log`; `driver-output.txt`; `drive.py` and `wire_relay.py`; `build-*.txt`; and screenshots and layout dumps in `live/`, such as `live/g5-empty-end.png`, `live/p7-empty-end.png` and `live/g5-home-server-cold1.png`. Hashes: sample `emptyCatalog` debug `829021ab32025c3323960c6e2ab2f664d26c3e52ad3d4ec3dcb3578428d91f91`; sample current debug `b6908547b79d64a892af685ea70b2f5d711ab8dee83a23ba882a1de824d1a6b6`; consumer device test on head `392d5d54144327e15187913c4d0fe9497a791b4c7ce1a980719e5dab7238364e`; consumer device test on base `4292bf2359d1e0fca3be195763a6b1bcfb25d9fb6ce01ae43f56aa5bfc209543`.

#### Repaired build device checks (2026-12-19)

Focused device QA passed on `c98f941fb9358e30a7daf829a58d76ac7aa150c1`. `SsrScreenViewportDeviceTest` ran and passed one test each on the Moto G5 (API 27) and Pixel 7 Pro (API 37). Both phones passed all 12 cold starts across `server-only` and `home` within 10 seconds. Live updates appeared without reopening the screen, and every `OpenScreen` viewport matched its earlier device and screen value. Section 20 and its border were fully visible above the bottom inset on both phones. The full device suites were not repeated on this revision. The four earlier baseline failures remain tracked in #189, #451 and #452.

The SM-P615 (API 36) returned 41 reports of text from the nodes TalkBack focused. Focus moved from the ticker through Sections 1 to 20 and back to the ticker, with one report for each of the 40 swipes after the initial focus. Reported bounds matched the screenshot outlines. The observer read the node text through Android accessibility, and speech was not recorded. The tablet's `server-only` viewport was 1333.3334 x 740 dp. The run used the `emptyCatalog` APK with SHA-256 `26a218cabb6150eae942337ba1e2367a7aa2949b22394a8f67e8d0ec12619729`. All three devices were restored and released.

Receipts are under `.crew/340-slice1/qa-repair-final/`, including `report.md`, `wire.log`, both viewport test outputs, `observer-output.txt`, the phone screenshots in `live/` and the tablet focus sequence in `walk/`. T148 has passing evidence on this candidate and stays unchecked until the landed revision is reconciled.

#### Retry repair device check (2026-12-19)

The Moto G5 (API 27) passed focused QA on `f3729a174a5fe38a894102e7350f94a011792c0a`, stacked on `f308eb031de45ddcb2570373c5fce07693bebb86`. `SsrScreenViewportDeviceTest` passed one test. Three cold opens each sent `360 x 568 dp` for `server-only` and `360 x 520 dp` for `home`. The ticker updated in the same session and Section 20 stayed above the bottom inset.

In a disposable fixture using the reviewed consumer and producer, retry after a 64 dp problem sent one `OpenScreen` at the parent-constrained `300 x 400 dp`. Reconnect after a server restart sent one open at the same size. Retrying while collapsed to 0 dp kept the last usable `300 x 400 dp` viewport. The late-response races are covered by the committed JVM regressions. The device run covered the viewport and retry scenarios above. The earlier TalkBack result remains recorded separately, and T148 stays open until the landed revision is reconciled.

Receipts, including the exact APK pins, wire logs and screenshots, are in the local archive at `.crew/archives/spec-0001-2026-12-19/fix-340-measure-screen-viewport/qa-retry-final/`.

The three device records above are older evidence, from 2026-12-19 or earlier, on the Moto G5, the Pixel 7 Pro and the SM-P615, each on the revision it names. All three predate the fix `fix(consumer): keep a retry made for a newer problem` (`6197042`) and the rewritten `SsrScreenViewportDeviceTest`, so none of them ran the retry epoch fix or the current test. With the fix, a retry request carries the count of answers its problem was made for, so a retry for a newer problem is kept and a second tap for one problem is not. The current `SsrScreenViewportDeviceTest` is the padded-viewport test rewritten to control its outer size and density. The record below covers the current pair.

#### Current stack device check (2026-12-20)

The Moto G5 passed physical QA with verdict GO on parent `8bb40aa298fe53fec17f3cafbb1dcf14b678c708` and child `38df324013d9c42ab391161a24d59293c96ee730`. The APKs were built on Linux, and the sample and retry servers ran on Linux behind an SSH tunnel and wire relays. The device was a Moto G5 (`0032283486`, API 27, `1080x1920`, density `480` / `3.0`) with `accessibility_enabled=0` and `window_animation_scale=1.0`. Its crash log was empty, and it was cleaned up and released.

- `SsrScreenViewportDeviceTest`, run with `am instrument`, passed 1 of 1 in 2.52 s.
- Sample `emptyCatalog`: 3 of 3 cold opens sent `360.0 x 568.0 dp`, in 6.64 s, 4.32 s and 4.02 s. The `ScrollView` was `[0,72][1080,1776]`, and `Section 20` was `[96,1584][350,1647]`, above the bottom inset.
- Sample `current` (`home`): 3 of 3 cold opens sent `360.0 x 520.0 dp`, in 4.08 s, 4.08 s and 3.89 s. The switch row was `[0,72][1080,216]`, `"Sample home"` was `[48,264][488,349]`, and the live ticker advanced from `0` to `7`.

In a disposable retry fixture with a `300 x 400 dp` parent and a `64 dp` Problem:

- Accepted-session retry (`retry-once`): the first `OpenScreen` on `conn=1` sent `300.0 x 400.0`. `Unavailable` measured `900x192 px` (`300.00x64.00 dp`). A single retry `OpenScreen` on the same `conn=1` sent `300.0 x 400.0`, and the screen recovered on `conn=1 attempt=2 run=1` at `900x1200 px`.
- Reconnect after a server restart (`reconnect-ok`, run 1 to run 2 through `SSRCOMPOSE_QA_RUN_ID=2`): `ConnectionEnded` measured `900x192 px` (`300.00x64.00 dp`). Retry measured the loading layout (`0x1200 px`) before opening `seq=2`. A single `OpenScreen` on `conn=3` sent `300.0 x 400.0`, and the screen rendered `Server run #2`.
- Collapsed fallback (`retry-once`): the host collapsed to `300 x 0 dp` (`900x0 px`) during `Unavailable`. The external Retry sent a single `OpenScreen` on `conn=4` that kept the last usable `300.0 x 400.0`. Expanding the host restored `900x1200 px`.

The double-tap and newer-error scheduler races stay covered by the committed JVM tests, because the disposable fixture recovers on attempt 2 or run 2. Rebasing onto `main` at `30ca2e4` and folding the commits left every `#453` and `#454` Kotlin file byte-identical to `8bb40aa` and `38df324` when the Moto G5 ran. After that run, `#453` also added the one-line stale-retry guard (`answers != documents.answers`) with its JVM regression test, and `#454` expanded the intrinsic-width JVM test to cover `IntrinsicSize.Min`. `#453` also made the error UI's retry in `SsrScreen` do nothing once a screen has replaced the problem, with a JVM regression test. The first guard narrows when a stale retry is taken in `ConsumerSession.answerRetries`; the committed JVM regression tests cover both guards, not that earlier device run, and none of these changes alters viewport geometry. No Gradle command ran on the Mac during this QA run. The earlier TalkBack evidence on the SM-P615 (API 36) stays recorded separately above. T148 stays open until verification on a landed revision, and #340 stays open for slice 2, the live viewport resize.

APK SHA-256 values:

- `consumer-androidTest-38df324.apk`: `3b6b5defe1a4933ec24179b083a28f9d8e672f55fe6947233e56affe9882fcfb`
- `sample-sample-app-current-debug.apk`: `cfd62f1851ec14c27cee70349b722043fe5fdd16fbc58140fe94285d6fde9c57`
- `sample-sample-app-emptyCatalog-debug.apk`: `4594b87976adce3fb89a3fc47b1b0f8c40bb333259879cab6374c592bf8d1f4b`
- `qa-retry-app-38df324.apk`: `1e9dce22b74bb50fa799d4fd226f6f85ac1eaec762212b0ae6b7a37811e9734e`

The local receipt is `.crew/340-repair-physical-qa/report.md`.

#### T148 result on the landed revision

Result: accepted. T148 is ticked in [tasks.md](tasks.md).

Revision: `0b5e3750`, on `main`. Device class: a Pixel 7 Pro running Android. The raw screenshots are not kept in the repository. The local receipt is `.crew/374-talkback/QA-REPORT.md`, with these captures in `.crew/374-talkback/shots/`:

- `fwd-01-server-update.png` and `fwd-02-section-1.png`: the first screen, server text and boxes.
- `fwd-15-section-14-after-scroll.png`: the list after it scrolled.
- `fwd-21-section-20-last.png`: Section 20, its whole box above the bottom inset.
- `update-a-server-update-3.png` and `update-b-server-update-13.png`: the server-driven update on the same node.

An earlier layout check on the #461 head `438a1ab6` is in `.crew/461-phone-final/QA-REPORT.md` (`t148-end.png`, `t148-end-layout.json`: the Section 20 box ends 48 px above the navigation bar).

What passed:

- Layout: the server text and boxes show as designed.
- Scroll: the list scrolls to the remaining content, and TalkBack scrolls it down to Section 20.
- Server update: the server-driven text update shows without reopening the screen.
- Accessibility: a TalkBack walk read the server update and Sections 1 to 20 in visual order, with no skips and no repeats. The accessibility tree read matched the text on screen.

One limit: TalkBack does not announce a text update by itself. The new value is read when focus returns to the node.

The earlier notes in this section stay as they were recorded.

## SC-017 checkpoint, Moto G6 (#343)

SC-017 is met when the median and the 95th percentile count all updates of a case, over its three runs. With one change a second the median is 7.68 ms. With one every 16 ms, the fastest rate the spec names, it is 7.8 ms, and one of those three runs alone has 8.12 ms, over the limit of 8 ms. The margin is small.

Measured on 2026-12-23 and 2026-12-24 on the Moto G6 (Android 9, USB power, idle), with the `bench` build of the sample: not debuggable, compiled ahead with `speed`, signed with a debug key. R8 was turned on for these runs with a local change, `isMinifyEnabled = true` for `bench` in `samples/app/build.gradle.kts`, because SC-017 speaks of a release build. The repository keeps it off, and the T150, T151 and T152 results in this file come from apps without R8, so do not compare them with the figures here. The sample server ran on a Mac over USB. Each row is three runs of 40 s, and in the comparison the order of the two apps changed from run to run. The time is the running time of the main thread from the decoding of one document to the decoding of the next, read from a trace.

| App, one of 1,000 rows changes once a second (`single-row-1000`) | Updates | Median (ms) | 95th percentile (ms) | Longest frame (ms) |
|---|---|---|---|---|
| Visiting only changed rows and two frames per update (#554) | 111 | 8.59 | 11.29 | 12.6 |
| Also sending off the main thread | 111 | 7.68 | 10.27 | 13.3 |
| Limit | | 8 | 16 | 33 |

The medians of the three runs with sending off the main thread are 7.62, 7.75 and 7.69 ms. A build of `main` before #554 had 10.23 ms at the median and 13.43 ms at the 95th percentile in another session of the same day, with three frames per update instead of two.

The work follows the change and not the screen. The same app ran the same change on other screens:

| Screen | Updates | Medians of the runs (ms) | 95th percentiles (ms) | Longest frame (ms) |
|---|---|---|---|---|
| 1,000 rows, once a second, second session | 111 | 7.68, 7.64, 7.73 | 10.4, 10.1, 10.7 | 12.1 |
| 1,000 rows, every 16 ms (`single-row-16`) | 300 | 7.57, 7.87, 8.12 | 10.1, 10.0, 10.2 | 16.2 |
| 100 rows, once a second | 110 | 9.92, 10.06, 10.20 | 19.4, 19.3, 19.9 | 25.4 |

The small screen takes more time because the phone runs slower there: it kept the processor at 652 and 1,401 MHz, and at 1,804 MHz with 1,000 rows, where the decoding keeps it busy. The mean time multiplied by the clock is 14 to 15 million cycles per update on both screens.

Limits:

- About 0.6 ms of the last step comes from the sample app, which counted its bytes on the main thread until now. An app that uses the library alone never paid for that.
- A screen where a component above 1,000 rows changes (`rows-1000`) stays at 22.4 ms at the median and 31.1 ms at the 95th percentile. That change asks for a new measurement of the component, and SC-017 does not name it.
- No update in these runs adds, removes or moves a row.

## SC-017 to SC-021 on the Moto G6 (#372)

These figures are from before `ScreenPatch` (T143 and T144). The run with patches is in [SC-017 to SC-021 with patches on the Moto G6 (#382 and #383)](#sc-017-to-sc-021-with-patches-on-the-moto-g6-382-and-383).

Measured on 2026-12-24 on the Moto G6 (Android 9, USB power, idle). SC-017, SC-019 and SC-021 are met. SC-018 is met in the two cases it names, and not for a screen that gets a new app component every 16 ms. SC-020 is not met.

| Criterion | Limit | Result | Met |
|---|---|---|---|
| SC-017, main thread for one changed row of 1,000 | 8 ms at the median, 16 ms at the 95th percentile, no frame over 33 ms | 7.68 ms, 10.27 ms, longest frame 13.3 ms with a change once a second. 7.8 ms, 10.0 to 10.2 ms, longest frame 16.2 ms with one every 16 ms, where one run of three had 8.12 ms at the median ([checkpoint](#sc-017-checkpoint-moto-g6-343)) | yes, with a small margin |
| SC-018, 1,000 rows with a change every 16 ms for ten minutes | no crash, at most 16 MB more memory at the peak than with one change per second | no crash, 10.1 MB more | yes |
| SC-018, updates that wait on the device in that run | at most one at a time | not counted. The server sends one document and waits for the answer ([rule 14](contracts/messages.md#rules)). | by design, not measured |
| SC-018, the newest state shows at up to one change every 16 ms | a screen shows | `row-on-top-16` did not show within 125 s ([memory and fast changes](#memory-and-fast-changes-sc-018)) | no |
| SC-018, small home screen changing every 100 ms | 5 shown updates per second on local Wi-Fi, 1 with 150 ms more each way | 9.2 to 9.4 on Wi-Fi, 2.8 with the delay | yes |
| SC-019, a change drawn on local Wi-Fi | under 100 ms at the median | 47.2 to 49.2 ms ([run](#sc-019-at-ten-changes-per-second-moto-g6)) | yes |
| SC-020, decoding and preparing one changed row of 1,000 | 50 ms at the median and at the 95th percentile | 118.4 ms and 148.6 ms | no |
| SC-021, server CPU per shown update of 1,000 rows | 122 ms | 21 to 26 ms, on another computer than the one of the limit | yes |

The sample app was the `bench` build, signed with a debug key and not debuggable, compiled ahead with `speed`. Its code is `6075206d`, which has the changes of #554 and of #555. Only the two results on Wi-Fi are older, from `6e1eb651` on 2026-12-23. The server of the `row-on-top` cases was the same code with the new probe screen. The sample server ran on a Mac with an M3 Pro, over USB with `adb reverse`, except for the two results on Wi-Fi. The app of the SC-017 and SC-020 results was built with R8, through a local change that the repository does not have. The app of the SC-018 and SC-021 results was built without it.

### Decoding and preparing (SC-020)

The time runs off the main thread, from the start of decoding a frame to the end of preparing the document for the screen. Preparing includes the confirmed form of a document that waits for a measurement. The time was read from log lines that a local patch adds. Each row is two runs of 60 s, after the first screen was shown.

| Screen | Updates | Decoding, median (ms) | Preparing, median (ms) | Both, median (ms) | 95th percentile (ms) | Longest (ms) |
|---|---|---|---|---|---|---|
| `single-row-1000`, one row changes once a second | 120 | 94.7 | 22.5 | 118.4 | 148.6 | 152.3 |
| `single-row-16`, one row changes every 16 ms | 668 | 90.1 | 23.7 | 116.2 | 145.5 | 169.1 |
| `row-on-top-1000`, a row is added on top once a second | 240 | 98.8 | 30.9 | 134.9 | 156.8 | 164.6 |
| `rows-1000`, a component above the rows changes once a second | 120 | 98.7 | 33.4 | 132.4 | 170.3 | 176.8 |

- One update is about 249 KB of CBOR, whatever the change is. Decoding it is 80% of the time, so no work on the preparing alone can reach the limit.
- A row added on top gives two documents for each change, because the new row holds an app component that the device measures first. The table gives the time of one document. Both documents of one added row together take 260.3 ms at the median and 299.9 ms at the 95th percentile, over 120 rows.
- Without R8 the first case took 144.7 ms at the median and 183.8 ms at the 95th percentile, over 179 updates.
- SC-017 and SC-019 are met and SC-020 is not. By its own words, the producer then sends only what changed: T143 and T144. The owner said yes to both on 2026-12-24.

### Memory and fast changes (SC-018)

| Screen | Time | Highest memory of the process (`VmHWM`) | Documents received / shown |
|---|---|---|---|
| `rows-16`, 1,000 rows, a change every 16 ms | 600 s | 163,068 kB | 2,371 / 2,371 |
| `rows-1000`, the same rows, a change every second | 600 s | 152,684 kB | 594 / 594 |

One run each. The server sends the next document only after the app answered the last one, so no second update waits on the device.

`home-100` showed 575, 579 and 577 updates in 60 s over USB. On Wi-Fi it showed 276, 280 and 282 in 30 s, in the run of 2026-12-23. With 150 ms more each way it showed 171, 165 and 170 in 60 s.

A screen that gets a new row on top every 16 ms (`row-on-top-16`) was not shown within 125 s, in three openings of three. Every new document asks for the size of a new component, so the app never has a document it can show. No crash came of it. The ten-minute run that SC-018 names uses another screen. But SC-018 also asks that a screen shows the newest state at any rate up to this one, and here it shows nothing.

### Commands

`samples/scripts/run-update-matrix.sh` ran the cases below over USB, with `ANDROID_SERIAL` set and these values. The [checkpoint](#sc-017-checkpoint-moto-g6-343) describes the runs of SC-017, and [its section](#sc-019-at-ten-changes-per-second-moto-g6) those of SC-019.

| Result | Values |
|---|---|
| SC-018, memory | `CASES="rows-16 rows-1000" RUNS=1 STILL_SECONDS=600 SCROLL_SECONDS=30` |
| SC-018, 150 ms more each way | `CASES="home-100" STILL_SECONDS=60 SCROLL_SECONDS=5 SSRCOMPOSE_SAMPLE_DELAY_MS=150` |
| SC-018 and SC-021, speed | `CASES="home-100 rows-1000 single-row-1000 single-row-16" STILL_SECONDS=60 SCROLL_SECONDS=5` |
| SC-020 | `CASES="single-row-1000 row-on-top-1000 single-row-16 row-on-top-16 rows-1000" RUNS=2 STILL_SECONDS=60 SCROLL_SECONDS=5`, with R8 and the log lines |

### Server CPU (SC-021)

`rows-1000` used 1,570, 1,250 and 1,230 ms of CPU for about 60 shown updates in each of three runs, so 21 to 26 ms each. The limit was set on a slower laptop, so this result does not say how much room is left there. The second half of SC-021, no rendering without an answer from the device, is held by `LiveScreenWindowTest`.

## SC-017 to SC-021 with patches on the Moto G6 (#382 and #383)

Measured on 2026-12-25 on the Moto G6 (Android 9, USB power, idle) at commit `e80774e0e`, which includes all slices of T143 and T144. The sample app was the `bench` build with R8 enabled through a local change, compiled ahead with `speed`, and signed with a debug key. Its SHA-256 is `f6cbffac959a01ab1dbe05d28d16cb881c7628c76ff942036f6978d857e69e53` for the USB runs and `25b824dcf35705494a61d0bc383ef7f4c9e6454053f4d7c9d1f1c8b6de21113e` for the Wi-Fi runs. The sample server ran on a Mac with an M3 Pro over USB with `adb reverse`, except for the Wi-Fi runs.

SC-020 is met with a large margin. SC-018 memory, SC-018 speed, SC-019 and SC-021 are met. SC-017 is not met: the phone keeps its processor slower between small updates, so the same work takes longer. `row-on-top-16` still does not show within 125 s.

| Criterion | Limit | Before patches | With patches | Result |
|---|---|---|---|---|
| SC-020, decoding and preparing one changed row of 1,000 (`single-row-1000`) | 50 ms median and 95th percentile | 118.4 ms / 148.6 ms | 20.40 ms / 24.25 ms | met |
| SC-017, main thread for one changed row of 1,000 (`single-row-1000`, 1/s) | 8 ms median, 16 ms 95th percentile, no frame over 33 ms | 5.63 ms / 7.58 ms / longest frame 6.6 ms in the second session (7.68 ms / 10.27 ms / 13.3 ms in the checkpoint, counted in another way) | 8.54 ms / 14.22 ms / longest frame 17.15 ms, and 8.79 ms / 17.44 ms / 16.3 ms in a second session | not met, [see below](#main-thread-with-patches-sc-017) |
| SC-018, 1,000 rows changing every 16 ms for 10 min vs once a second | no crash, at most 16 MB more peak memory | no crash, 10.1 MB more (163,068 vs 152,684 kB) | no crash, 4.0 MB more (136,964 vs 132,836 kB) | met |
| SC-018, updates that wait on the device | at most one at a time | not counted | not counted | by design, not measured |
| SC-018, newest state at up to one change every 16 ms (`row-on-top-16`) | a screen shows | did not show within 125 s | did not show within 125 s (324 whole screens, 0 patches, all `pending=true`) | not met |
| SC-018, `home-100` changing every 100 ms on local Wi-Fi | 5 shown updates per second | 9.2 to 9.4/s (276 to 282 in 30 s) | 9.4 to 9.5/s (282 to 285 in 30 s) | met |
| SC-018, `home-100` with 150 ms delay each way | 1 shown update per second | 2.8/s (165 to 171 in 60 s) | 2.8/s (170 to 171 in 60 s) | met |
| SC-019, change drawn on local Wi-Fi (`home-100`, 10/s) | under 100 ms median | 47.2 to 49.2 ms | 28.6 to 40.7 ms | met |
| SC-021, server CPU per shown update of 1,000 rows (`rows-1000`) | 122 ms | 21 to 26 ms | median 28 ms (24 to 45 ms), same as pre-patch server in the same session | met |

### Decoding and preparing with patches (SC-020)

Two runs of 60 s per screen, after the first screen was shown. The total is decoding plus all preparing. Every revision between start and end was logged, with zero whole screens and zero `PatchNotApplied`. 197 of 200 samples of the processor clock read 1,804.8 MHz (2 at 1,689.6 MHz, 1 at 1,401.6 MHz).

| Screen | Updates (patches / whole / refused) | Patch bytes (p50 / p95 / max) | Decode (p50 / p95 / max ms) | Apply (p50 / p95 / max ms) | Confirm (p50 / p95 / max ms) | Total (p50 / p95 / max ms) |
|---|---|---|---|---|---|---|
| `single-row-1000` | 120 (120 / 0 / 0) | 166 / 168 / 168 | 0.82 / 1.01 / 1.16 | 19.51 / 23.34 / 26.26 | 0.00 / 0.00 / 0.00 | 20.40 / 24.25 / 27.17 |
| `single-row-16` | 2,233 (2,233 / 0 / 0) | 170 / 170 / 170 | 0.42 / 0.67 / 2.12 | 10.41 / 16.39 / 33.05 | 0.00 / 0.00 / 0.00 | 10.88 / 17.05 / 35.05 |
| `row-on-top-1000` | 240 (240 / 0 / 0, 120 pending) | 10,372 / 10,375 / 10,375 | 5.15 / 9.36 / 16.58 | 39.33 / 63.60 / 79.69 | 2.56 / 4.28 / 9.15 | 46.69 / 85.55 / 100.41 |
| `rows-1000` | 120 (120 / 0 / 0, 120 pending) | 201 / 201 / 201 | 0.86 / 1.13 / 1.26 | 16.66 / 19.41 / 24.36 | 7.02 / 7.83 / 13.62 | 26.08 / 29.97 / 40.27 |

- `row-on-top-1000` keeps 1,000 rows with a `key`: each second it adds one on top and drops the last one. Such a change sends two patches, because the new row holds an app component that the device measures first. Decoding and preparing both takes 97.15 ms at the median and 138.81 ms at the 95th percentile, over 120 changes. The table gives the time of one patch. A new row of text only was not measured.
- `row-on-top-16` (one opening of 125 s, 45 of 47 clock samples at 1,804.8 MHz) did not show a screen: 324 whole screens, 0 patches, 0 refused, all `pending=true`. Because every new document asks for a new component size, the app never holds a shown document for the producer to patch from.

### Main thread with patches (SC-017)

Three traced runs per screen (`single-row-1000` for 40 s, `single-row-16` for 20 s, after 12 s warmup). The traces used `atrace` without the `QaProbe` tracer patch, so update time was measured from `Choreographer#doFrame` groups separated by under 200 ms (two frames per update). It is the running time from the start of the first frame to the end of the second, so work between the two frames counts. The processor speeds come from the trace. A sample every 3 s does not show them: it read 1,804.8 MHz nearly all the time.

- `single-row-1000`: 115 updates (230 frames). Per-update main-thread running time: 8.54 ms median (run medians 8.42, 8.56, 10.89 ms), 14.22 ms at the 95th percentile, 18.42 ms max. Per-frame running time: 4.67 ms median, 9.64 ms p95, 14.34 ms max. Per-frame wall max: 17.15 ms.
- `single-row-16`: 2,001 frames. Per-frame running time: 4.04 ms median (run medians 1.96, 4.04, 4.28 ms), 7.71 ms at the 95th percentile, 9.88 ms max. Per-frame wall time: 4.76 ms median, 8.46 ms p95, 11.21 ms max.

A second session compared the server from before patches, which sends whole screens, with the current one. Same phone, same app, `single-row-1000`, three runs of 40 s each, in turns. The time is counted as above. The last column is the same work as if the processor ran at 1,804.8 MHz all the time.

| Server | Updates | Median (ms) | 95th percentile (ms) | Longest frame (ms) | Processor speed during the work | Median at full speed (ms) |
|---|---|---|---|---|---|---|
| Whole screens | 114 | 5.63 | 7.58 | 6.6 | 1,804 MHz for 99% | 5.63 |
| Patches | 114 | 8.79 | 17.44 | 16.3 | 652 MHz for 53%, 1,401 MHz for 45% | 6.51 |

Decoding a whole screen keeps the processor busy, so it is at full speed when the main thread starts. A patch of 166 bytes does not, and the phone lowers the speed. The same was seen with 100 rows in the [SC-017 checkpoint](#sc-017-checkpoint-moto-g6-343). At the same speed a patch costs the main thread about 16% more, and this run does not show why. Without the work between the two frames, the median with patches is 7.45 ms in the first session and 7.65 ms in the second. The checkpoint counts from the decoding of one document to the decoding of the next, so do not compare these times with the 7.68 ms there.

### Memory, speed, Wi-Fi and server CPU (SC-018, SC-019, SC-021)

For SC-021, `changeP50`, `changeP95`, bytes and GCs are the medians of the three runs.

- SC-018 memory (one run of 600 s each, 408 of 418 clock samples at 1,804.8 MHz): `rows-16` received 7,071 and showed 7,070 documents (1,420,888 bytes, `VmHWM` 136,964 kB, no crash, 261 GCs). `rows-1000` received and showed 596 documents (120,470 bytes, `VmHWM` 132,836 kB, no crash, 29 GCs).
- SC-018 speed with `SSRCOMPOSE_SAMPLE_DELAY_MS=150` (three runs of 60 s, 71 of 74 clock samples at 1,804.8 MHz, Mac load 7.51 8.04 8.75): `home-100` showed 170, 171 and 171 updates (34,503 to 34,877 bytes).
- SC-019 and SC-018 Wi-Fi (108 of 109 clock samples at 1,804.8 MHz, Mac load 5.37 to 10.43 during `home-100` and 14.08 to 44.82 during `home-1000`):
  - `home-100` (10/s, 30 s): 285, 284 and 282 shown updates; `changeP50` 40.7, 28.6 and 30.1 ms; `changeP95` 50.4, 37.3 and 42.3 ms; 0 frames over 33 ms; 57,505 to 58,034 bytes.
  - `home-1000` (1/s, 60 s): 59, 60 and 59 shown updates; `changeP50` 109.8, 105.9 and 117.5 ms; `changeP95` 251.8, 225.5 and 250.3 ms; 0 frames over 33 ms; 12,007 to 12,211 bytes.
- SC-021 (`rows-1000`, three runs of 60 s each, 72 of 76 and 75 of 75 clock samples at 1,804.8 MHz):
  - With patches (Mac load 3.43 5.58 7.49): server CPU 2,630, 1,420 and 1,650 ms for 59 shown each (median 28 ms/shown); `changeP50` 68.1 ms; `changeP95` 91.3 ms; 11,832 bytes received; 2 GCs (648 ms).
  - Pre-patch server, whole screens only (Mac load 7.84 6.93 7.62): server CPU 2,660, 1,670 and 1,400 ms for 60, 59 and 59 shown (median 28 ms/shown); `changeP50` 189.3 ms; `changeP95` 249.3 ms; 14,684,379 bytes received; 15 GCs (3,995 ms).

## Decoding and applying a patch, Moto G6 (#382)

The [gate of slice 1](design/R20-sending-only-what-changed.md#slice-1-a-patch-and-how-it-is-applied) is passed: a patch of one changed text on a screen of 1,000 rows takes 8.11 ms at the 95th percentile, and the limit to go on is 30 ms.

Measured on 2026-12-24 on the Moto G6 (Android 9, USB power, idle), with the `bench` build of the sample: not debuggable, with R8, compiled ahead with `speed`, signed with a debug key. A throwaway screen held the document and hand-made CBOR frames. It had no server and drew nothing. Each case ran 60 times as a warmup and then 200 times with a pause of 100 ms, on a background thread.

| Case | Frame (bytes) | Median (ms) | 95th percentile (ms) | Longest (ms) |
|---|---|---|---|---|
| Patch, one text | 123 | 6.21 | 8.11 | 15.77 |
| Patch, one row added on top and the last one removed | 10,322 | 23.94 | 40.67 | 43.46 |
| Patch, one pending component and its confirmation | 150 | 11.78 | 24.55 | 26.87 |
| Whole screen, decode only | 248,589 | 104.81 | 114.02 | 115.16 |
| Whole screen, decode and index | 248,589 | 108.45 | 115.98 | 117.55 |

- The time covers the decoding of the frame and all checks and indexes in `core`. The indexes of the consumer are not in it, since slice 2 adds them.
- A row on top moves 1,998 nodes, so its frame carries a new place for each. The gate does not count this case.
- The same app as Android compiles it at the install (`speed-profile`) had 10.93 ms at the 95th percentile for one text, and 103.04 ms for the whole screen.
- Later changes are not in these figures: the check for repeated child lists keeps one set per parent, runs of places are in rising order, and a child list without a change is no longer copied.

## Memory per session with patches (#382)

The producer keeps the document the device shows, to find what changed. That costs at most 60 KB of heap per session on the 50-row `rows` screen of the load test. A session there takes at most 1,206 KB, heap and native memory together. The budget is 2,867 KB.

Measured on 2026-12-25 on the Linux server (OpenJDK 21, heap 2 GB) with the [load test](quickstart.md), on the revision that sends patches and on the one before it, in turn. Each figure is the median of three runs, in KB in use per session after a collection. `rows` held 500 sessions and `rows-1000` held 60. The client kept no document.

| Screen | After the last update | Heap before | Heap with patches | Difference | Heap and native before | Heap and native with patches |
|---|---|---|---|---|---|---|
| `rows` | shown | 807 | 828 | 21 | 1,108 | 1,154 |
| `rows` | waits for its answer | 812 | 872 | 60 | 1,145 | 1,206 |
| `rows` | declined | 813 | 849 | 36 | 1,138 | 1,159 |
| `rows-1000` | shown | 15,843 | 16,217 | 374 | 16,821 | 17,193 |
| `rows-1000` | waits for its answer | 15,841 | 17,114 | 1,273 | 16,677 | 18,051 |
| `rows-1000` | declined | 15,843 | 16,678 | 835 | 16,611 | 17,591 |

- The heap figures of the three runs differ by at most 1.1%. The native ones differ more, so small differences in the last two columns mean little.
- The budget is for a normal screen. A session of the 1,000-row screen took about 16 MB before patches too.
- Eight runs were repeated because the producer reported `SceneThreadHeld` just over its limit of one second. The machine ran other builds at the same time. It happened on both revisions.

One run: `./gradlew :producer:loadTest -PloadHeap=2g -PloadArgs="sessions=500 stage=100 screen=rows answer=waiting"`. `answer` is `shown`, `waiting` or `declined`. The 1,000-row runs use `sessions=60 stage=20 screen=rows-1000`.

## 10,000 sessions on one server (#386)

The server held 10,200 sessions of the 50-row `rows` screen at once. From 1,000 to 10,000 sessions, each one more took 1,126 KB, heap and native memory together. The budget is 2,867 KB. Memory was not read again after the last 200 sessions. New sessions got their first screen in under 1 second while 10,000 others were open. One state write that every screen shows is slow: the last session had it after 4.5 seconds.

Measured on 2026-12-26 on the reference laptop of [ADR 0026](../../docs/adr/0026-producer-measures-text-with-layoutlib.md) (Ryzen 7 5800H, 8 cores and 16 threads, 31 GB, governor `powersave`, OpenJDK 21), on revision e80774e0e with the changed load test described below. The heap was 10 GB, the memory limit of the process group 18 GB, with no swap. It is one run. The client was in the same process.

| What | Result |
|---|---|
| Heap for each session, from 1,000 to 10,000 | 854 KB |
| Native memory for each session, from 1,000 to 10,000 | 272 KB |
| Resident memory of the process at 10,000 sessions | 13 GB, of which 10 GB is the heap it was given |
| First screen of 200 sessions that arrive at 20 per second | median 497 ms, 95th percentile 522 ms, longest 529 ms |
| New screens per second at that rate | 19.1 |
| One state write that 10,200 screens show, median of 20 | first session after 4.9 ms, half after 2,256 ms, last after 4,521 ms |
| The wait of the last session in that write, divided by all sessions | 0.44 ms |
| Frames sent per second over the 20 writes | 2,115 |
| Load average at the end | 4.9 |

- SC-005 is met at this rate for the server's share. The network and the device are not in the figure.
- SC-011 also asks for 10 served catalog versions. This run served one, so T103 still has to show that part.
- The first screen takes longer with many open sessions. In a small run on the same day, with `sessions=60 stage=20 rate=20` and a heap of 2 GB, the median was 15 ms.
- The producer reported `SceneThreadHeld` ten times, for 1.2 to 2.9 seconds. Nine of them came during the state writes. While the scene thread is held, no other session gets an update.
- The machine was idle for 61 to 91% of each 30 seconds. The run itself uses a part of that.
- Two earlier runs stopped at such a report, one of them at the first session, where the first screen of a new process took 1.0016 seconds. The load test now prints the report and goes on.

The run: `systemd-run --user --scope -p MemoryMax=18G -p MemorySwapMax=0 ./gradlew --no-daemon --max-workers=3 :producer:loadTest -PloadHeap=10g -PloadArgs="sessions=10000 stage=1000 rate=20"`.
