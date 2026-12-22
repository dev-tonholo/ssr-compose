# Drawing interface for the child lambda (#444)

Details of [R20, the child lambda](../research.md#drawing-interface-for-the-child-lambda-444).

[#444](https://github.com/dev-tonholo/ssr-compose/issues/444) found that the composable lambda which draws each child is tracked by Compose's `ComposableLambda`. On every update, Compose searches the list of tracked callers once per row, and the list is emptied on each update, so one update costs a search that grows with the square of the row count. The owner chose option (d) of [decision 4](T141-placing-near-the-viewport.md#owner-decisions) on 2026-12-19. The approved fix replaces that lambda with an internal drawing interface in both render paths. Only `consumer` internals change: no public API, wire format, producer change or ADR.

## The approved interface

- A new internal interface `NodeDrawing` with one composable function, `Draw(node)`. A class instance is not wrapped in the tracked lambda, so there is no list to search.
- Document path: `PlacedNodes` and `ScrolledNodes` take a `NodeDrawing` instead of a composable lambda. `DrawnNode` remembers one `DrawnChildren` holder (fonts, component and the scroll indexes), so an unchanged row does not run again.
- Slot path: `SlotContentBox` takes a `NodeDrawing`, and `slotComposable` remembers one `SlotChildren` holder for the host.
- Both callers change in the same commit, because they share the parameter.
- The `ScrollIndexes` holder that `ShownScreen` remembers, from T141, stays as it is.

## What must stay true

| Behaviour | Check | State |
|---|---|---|
| Keys and slot state: nodes are keyed by `node.id`, and slot content keeps its state when rows move | New slot state test. It fails when `key(node.id)` is removed | Passes on the host, consumer JVM tests on `perf/444/child-drawing` |
| Rows are drawn by the app's current bindings | Bindings change test. It fails when the holder is remembered without its keys | Passes on the host, consumer JVM tests on `perf/444/child-drawing` |
| Layout: placement comes from the document, with the same scroll window | `PlacedNodesTest`, `ScrollWindowTest`, `ScrollWindowDensityTest` | Passes on the host, consumer JVM tests on `perf/444/child-drawing` |
| Every child, far ones too, is composed and measured | `FarComponentMeasuredTest` | Passes on the host, consumer JVM tests on `perf/444/child-drawing` |
| Scroll offset is kept across an update (`rememberScrollState` is not touched) | `ShownStateTest`, and a device check: the offset does not move across 5 updates | `ShownStateTest` passes on the host on `perf/444/child-drawing`; Moto G6 held check passed on the head: row 500 kept its bounds across 60 updates |
| Accessibility tree and scroll actions do not change | `ScrollAccessibilityTest` on an emulator | Compiles on `perf/444/child-drawing`; physical Pixel 7 Pro run: `ScrollAccessibilityTest` passed 4 of 5 on both the head and main, with the same fifth test failing (#451). No emulator run |

## Prototype benchmark on the Moto G6 (done)

This is the three-arm experiment from the #444 design. It used one APK built from commit `399508eb` plus a throwaway patch, which was reverted afterwards. The arms were `main`, `tracked` (new lambda each composition, tracking on) and `untracked` (the same, tracking off). The workload was `rows-1000` with still content, on a Moto G6 (Android 9).

| Arm | Untraced GC-free frame median (ms) | Frames |
|---|---|---|
| `main` | 356.0 | 6 |
| `tracked` | 366.3 | 6 |
| `untracked` | 19.4 | 6 |

- Caller scopes were about 2,000, 2,000 and 0. Row bodies per traced update were about 2,000 in each arm.
- The traced last bucket over the second was 3.73 for `main`, 3.52 for `tracked` and 1.00 for `untracked`. The per-row cost went from rising to flat.
- The app's own recorder, whole run: `changeP50` was 746.5 and 758.0 ms on `main` and 403.6 and 410.6 ms on `untracked`. `frameP95` fell from about 538 ms to about 135 ms. GC time did not change.
- This proves the cause on this screen and device. It does not test the production code.

Limits of the prototype:

- The Mac was under load during the untraced runs (1-minute load up to 20), and during the traced captures (up to 188). The two untraced arms of each pair agree.
- One round, one device.
- The production candidate was not run on the device.
- The slot path, first composition and the `component` lambda in `ShownScreen` were not measured on the device.

## As-shipped benchmark (T145, open)

The as-shipped code ran these checks on 2026-12-19. Candidate `447fcbae` against main `6a9c01d3`, with neither side containing #340. The Moto G6 (Android 9) is the gate. Numbers, commands, failed attempts and raw file paths are in [measurements.md](../measurements.md).

Outcome: the #444 gate is GO on its assigned scope. T145 and SC-017 (8 ms) stay open. No speed claim is made for a large slot or for first composition.

- Moto G6, `rows-1000`, scored from a trace with the trace callback off: GC-free median 10.7 ms over 12 updates, against a limit of 21.3 ms. Main is 357.1 ms over 9 updates, inside its control band. Pass. About half the updates on each side had GC and were left out, and the matrix `changeP50` on `rows-1000` is still 403.9 ms on the head (773.0 ms on main). So 10.7 ms is not a speed claim for every update.
- Moto G6, traced: child bodies per update are 2 on the head, on both rows and nodes. Main has 2002 on rows and 5051 on nodes. Pass.
- Update matrix, 3 runs per case, 9 per side, all six still and scroll rows for `frameP95` and `changeP50`: the worst relative change is +2.2% (`changeP50`, `home-1000` scroll), under the 10% limit. Pass.
- Scroll to row 500: its bounds stayed the same across 60 received updates, and the top ticker was newer after scrolling back. Head only. Pass.
- Visual, night mode on, Moto G6: `rows-1000`, `rows-panel-0` and `home-1000` with the panel open match main, apart from the ticker and the clock. The sample app draws a light window, so this is not a dark theme check.
- Visual, night mode off, Pixel 7 Pro: the same three views match main, apart from the clock and the ticker. A short gap at 5 seconds after a panel tap appeared once in three opens on each side. Main has it too, so it is a shared observation. No equal rate or duration is claimed.
- Visual, dark fixture, Moto G6: both scrolled documents and the open slot passed paired visual QA with the same QA-only palette. See [the dark-theme captures and limits](../measurements.md#paired-dark-theme-check).
- Device test classes, physical Pixel 7 Pro, not an emulator: 9 of 10 pass on the head and on main. Both fail the same way: `ScrollAccessibilityTest` sees Row 994 at the end of the list. Tracked in #451. The functional report `.crew/qa-444-functional/REPORT.md` reads NO-GO because of this failure. Main shows the same failure, so the failure does not separate the two. This is not a clean device suite.

Not verified: SC-017 (8 ms, and the 16 ms and 33 ms limits), SC-018 to SC-021 (update backlog, crashes, memory, the 100 ms home screen rate, the measuring round trip, server CPU), T145, a large slot, first composition, and the `component` lambda in `ShownScreen`. The runs used bench builds (`assembleCurrentBench`), and the spec asks for release builds on the reference device.

The Moto G5 is an extra low-end target only. Its results would add to the G6 results and would not replace them. No G5 run has been done yet.

## SC-020 release checkpoint (T145, open)

The Moto G6 ran the locally signed `currentRelease` build from `683103dd` with scratch-only timing on December 20, 2026 UTC. SC-020 failed its timing limit, and the measured work stayed off the main thread. Decode dominated the cost. See [the release measurements and evidence](../measurements.md#sc-020-release-checkpoint-moto-g6). T145 stays open for the remaining criteria, including SC-017 and SC-019 before the ScreenPatch decision.
