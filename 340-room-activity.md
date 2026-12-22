Crew role: worker · Dispatched by: engineering-manager · Item: #340 (live resize, a throwaway test screen for the phone checks)

# Goal and why

An open server screen now follows the space the app gives it: the keyboard, a pane that opens, a split screen. The code is ready. Before it can be merged, nine checks must run on a real phone. The sample app cannot change its own space on command and does not say when a new document was drawn. Build the test screen that does both. It is never merged. Someone else runs it on the phone.

# Size

Medium: one activity and three or four small classes in the benchmark source set, about 400 lines, with tests for the parts that need no Android.

# Skills

`build-and-verify` before the first Gradle command.

# Base

Branch `crew/340-live-viewport-ported`, commit `4ab76c0a`. Your branch: `crew/340-room-activity`.

# Facts and decisions

- The benchmark source set of the sample app is `samples/app/src/bench/`, with its tests in `samples/app/src/bench/test/`. `BenchmarkActivity.kt` shows how a screen is opened there: `SsrScreen` with `homeBindings()`, the connection of `client.openSampleConnection()`, and extras from the intent through `IntentExtras`. The `bench` build type is not debuggable and is signed with the debug key.
- Add `RoomActivity` next to it and to `samples/app/src/bench/AndroidManifest.xml`, exported, with `android:windowSoftInputMode="adjustResize"`, `android:screenOrientation="locked"` and `android:launchMode="singleTop"`. Change nothing in `consumer`, `core` or `samples/server`.
- Intent extras of the first start: `screen` (for example `rows-1000` or `rows-panel-0`), `label` (a file name of letters, digits and hyphens) and `script`, which may be empty.
- The script is a list of steps separated by commas, run in order once the first document is on the screen and two seconds have passed:
  - `bottom:<dp>` and `end:<dp>` set the padding under and beside `SsrScreen` in one step, so the space changes at once. 0 brings the full space back.
  - `slide:<dp>:<ms>` moves the bottom padding to that value in even steps, one for each frame, over that time, the way a keyboard or a divider moves.
  - `wait:<ms>` waits.
  - `settle` waits until the last change is drawn (below), at most 10 seconds.
- `onNewIntent` with a new `script` runs it on the open screen, so a tester can start a step by hand.
- The connection is wrapped once, in the way `CountingConnection` does it. The wrapper keeps the time (`SystemClock.uptimeNanos()`, or `uptimeMillis()` below API 35: check what the minimum SDK of the sample allows), the direction and the raw bytes of every frame. It decodes nothing while a script runs, because decoding a screen of 1,000 rows on the phone would change what is measured. The frames are decoded with `MessageCodec.json()` when the script has ended.
- The app sends `ScreenApplied(revision, shown = true)` in the frame that drew the document. So a change is "drawn" when the first `ScreenApplied` with `shown = true` leaves for a revision whose document has the size of the new space. Take the document's size from its root node. Compare it with the size in the `ViewportChanged` that followed the change, within 0.5 dp.
- After a script, write `<label>.room` into the app's external files folder, and the same lines to logcat with the tag `ROOM`. One line for each change:

```text
ROOM change=3 step=bottom:200 at=123456.7 layouts=1 sent=1 sentAfterMs=112.4 size=360.0x320.0 screenAfterMs=301.9 drawnAfterMs=344.0 mainCpuMs=61.2 revision=14
```

  - `layouts`: how many sizes `SsrScreen` was laid out with between this change and the next one, from an `onSizeChanged` outside it. For a `slide` that is one for each step.
  - `sent`: how many `ViewportChanged` left between this change and the next one. `sentAfterMs`, `screenAfterMs` and `drawnAfterMs` count from the change, or from the last step of a `slide`.
  - `mainCpuMs`: processor time of the main thread from the change to the draw (`Debug.threadCpuTimeNanos()` read on the main thread).
  - A figure that was not seen prints `n/a`, never 0.
- Then one line `ROOM total` with: screens received, screens acknowledged with `shown = true`, with `shown = false`, screens never acknowledged, `OpenScreen` and `ViewportChanged` sent, connections opened. And one line for each `OpenScreen` and `ViewportChanged` in the order they left, with its time and size. Keyboard checks change no padding, so these lines and the layout sizes must also be written with an empty script: write a layout line for each new size, `ROOM layout at=... size=...`, and write the file again when `onNewIntent` brings the script `report`.
- Counting starts again after a `report`, so that a tester can separate one keyboard move from the next. The kept frames are dropped then too.
- Frames of `rows-1000` are large and the screen ticks, so keep at most the frames of the last 5 minutes and say in the total line when frames were dropped.
- The phone has Android 9 (API 28) and 3 GB of memory.

# Files to change

`samples/app/src/bench/AndroidManifest.xml`, new files in `samples/app/src/bench/kotlin/dev/tonholo/ssrcompose/samples/app/` and `.../harness/`, and tests in `samples/app/src/bench/test/kotlin/dev/tonholo/ssrcompose/samples/app/harness/`.

# Proof

Tests first for what runs without Android: reading a script (good steps, an unknown step, a wrong number), and the report from a made-up list of frames and changes. For the report at least:

| Test | Break |
|---|---|
| given a screen of the old size after a change, when it is acknowledged, then the change is not drawn yet | Take the first acknowledgement |
| given a change that sent nothing, when reported, then its times are `n/a` and `sent` is 0 | Print 0 |
| given a slide of ten steps, when reported, then times count from the last step | Count from the first |
| given an acknowledgement with `shown = false`, when reported, then it does not count as drawn | Ignore `shown` |
| given two sizes sent for one change, when reported, then `sent` is 2 | Stop at the first |

# Commands

- `./gradlew -p samples/app check assembleCurrentBench`, on each code commit
- No full check of the repository: only the sample app changes. Run `./gradlew -p samples/server installDist` once, to show that the base builds.

# Out of scope

Running on a phone, tuning the 100 ms wait, code outside `samples/app/src/bench`, documents.

# When stuck

If `SsrScreen` sends `ScreenApplied` at another moment than the frame that drew the document, say so with `path:line` and measure to that moment anyway. If the size of a document cannot be read from its root node, stop and report what it holds.

In the report, add the exact `adb` commands for: starting `rows-1000` with a script of ten height changes with `settle` between them, starting `rows-panel-0` with an empty script, asking for a report, and reading the file.
