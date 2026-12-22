CHANGES REQUESTED

Reviewed `0dbfce46..6d4a512`. Probes were throwaway files in separate worktrees. Nothing on the work branch changed.

## Findings

### 1. Major: a stale size is still confirmed, the race is not removed

Where: `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/screen/PendingMeasure.kt:100-103` and `internal/measure/MeasureCollector.kt:87-89`.

Cause: `follow` can end inside a frame (in the trampoline flush of `render()`). The collector then assumes that this frame's layout takes the slot over and remeasures it before it decides. That holds only if the layout has heard about the write to `held`. Another thread can take the pending apply notification first. `Snapshot.sendApplyNotifications()` does that, and so does any `MutableSnapshot.apply()`, even with nothing to apply. Its observers then run on that thread. The layout invalidation is posted to the main queue and arrives too late. The slot is recomposed in that frame but the host is not measured, and the collector confirms the size from before the growth.

In the contract test the other thread is the producer: `producer/.../internal/SnapshotNotifier.kt` registers a process wide write observer and sends apply notifications on `Dispatchers.Default`. In an app it can be any background `Snapshot.withMutableSnapshot`.

The fix in `6d4a512` only narrows the window: another thread can still take the changes between line 100 and line 103, and `sendApplyNotifications` then has nothing to send.

Proof, all with a card of 40 dp that an effect grows to 60 dp:

| Probe | `0dbfce46` | `2ee9fcd` | `6d4a512` |
|---|---|---|---|
| Forced order (below), one run | not run | `shown=true`, report 40 | `shown=true`, report 40 |
| Forced frame cut, no other thread | not run | `shown=false` | `shown=false` |
| Background thread looping `Snapshot.withMutableSnapshot {}`, no sleeps | 0 of 400 and 0 of 1500 | not run | 1 of 400 and 2 of 1500 wrongly shown |
| Contract test, one JVM per run | not run | 8 of 80 failed | 1 of 220 idle, 0 of 220 with 4 busy loops |

The forced order: the card's effect posts `scene.render()` to the main queue, so `follow` ends inside that render. Right after the writes of `follow`, a thread named `thief` calls `Snapshot.sendApplyNotifications()`, the main thread sleeps 100 ms, and an apply observer registered before the scene sleeps 600 ms on the thief thread. The log then shows `follow end waits=true`, no measure of the host in that render, and `collect resumed confirmed=true`. The sleeps only force the order. The third row needs none.

The server is told `shown = true` for a box that does not fit, which breaks the first invariant of the design. The base did not do this in the same probe.

Suggested fix: do not let the collector decide on a held document until the off-screen tree it reads was measured after the last recomposition. For example, the measure block of `PendingHost` tells the collector that it has measured this document, and the first flush waits for that. The path with no measure pass needs its own remeasure (`premeasure` again on the handle). Neither was tried. It needs a test that takes the notification from another thread.

### 2. Medium: a component that grows while the host is not measuring is accepted

Where: `PendingMeasure.kt:107-112` and `MeasureCollector.kt:87-89`.

Case: the host stopped measuring (a `GONE` view), then a pending card of 40 dp arrives whose effect grows it to 60 dp.

- `0dbfce46`: `ComponentMeasured [60]`, `ScreenApplied(shown = false)`.
- `6d4a512`: `ComponentMeasured [40]`, and when the host measures again `[60]` and `ScreenApplied(shown = true)`.

So the new `composeHeld` path promotes the document from a size nobody measured after the effect. The worker's report names the case but says no `ScreenApplied` follows. It does follow once the host measures again. Rule 3f of `messages.md`, as this change words it, also does not hold here. The fix for finding 1 should cover this path.

### 3. Medium: the new ADR paragraph is in the header

Where: `docs/adr/0039-one-frame-in-flight-and-the-device-confirms.md:5`.

The paragraph "The device also decides sooner" sits between the `Status` and `Date` bullets. The design places it under "Decision", after the paragraph slice 1 added (now line 43). It splits the header list and comes before the context it refers to. Fix: move it below line 43.

### Minor and nits, they do not block

- `consumer/src/jvmTest/.../MeasureOnArrivalTest.kt`, the slot test (design test 10): leaving the slot states out of `owns` fails no test. The worker says why.
- `PendingMeasure.kt:139`: removing the problem check fails no test.
- `PendingHost.kt:50` (`DisposableEffect` calls `release`) and `PendingMeasure.kt:97` (`offScreen = null`): removing either fails no test.
- `ConfirmedShowContractTest`: removing only the `yield()` stays green (3 of 3), so it does not protect what design point 13 asks. It is red 3 of 3 when the written state check goes too.
- `f0c11d0` and `2ee9fcd` hold a contract test that fails about 1 run in 10, so these commits do not pass alone every time.
- A document that arrives after a rejected one, while the host is not measuring, gets `shown = false` with no report. The base does the same.
- The delivery is 1915 changed lines, over the 1200 of a pull request. The worker proposes a cut.

## The six points to look at

1. The race: finding 1. The fix makes it rare and does not remove it.
2. `sendApplyNotifications`: it tells every apply observer of the process on the main thread, which is what Compose does itself a moment later. A change is taken once, so nothing is lost or repeated, but which thread takes it is not fixed (finding 1). `follow` runs from an effect, not inside composition or measure. `statesWrittenWhile` already advances the global snapshot twice per arrival, when it registers and when it disposes its observer.
3. Arrival during a held document, cancel in the yield, replaced by a problem: every case probed or covered by a test gave exactly one `ScreenApplied` per revision, and as many disposals as compositions once the tree was to go. Cancel in the yield is covered by the `PendingMeasure` test, which fails when the dispose leaves `finally`.
4. Effects: compositions, disposals, `LaunchedEffect(Unit)` and keyed effect starts are the same on base and head for three matching updates, a rejected update then settled, two rejected then a matching one, a first pending document, and an update that grows. No double start. Counts differ only where the host is not measuring, which is the intended new composition.
5. 100 components that all change, desktop, median of the last 50 of 150 updates, two JVMs: longest main thread block 6.1 to 7.9 ms on the base and 4.1 to 8.9 ms on the head (`follow` alone 4.1 to 7.4 ms). No regression seen on the desktop. No phone.
6. Write observer: Compose calls it under its snapshot lock (`Snapshot.kt`, `GlobalSnapshot`), so the plain list is safe. A write from another thread only costs one frame. 200,000 writes took 5.2 to 5.6 ms without it and 5.8 to 7.1 ms with it.

## Checks

1. Item brief: slice 3 and its five extra points are there, and the changed files are in `consumer`, the contract tests and the named documents. The gaps are the worker's "no" points and finding 3.
2. Callers and readers: followed through `follow`, `composeHeld`, `collect`, `confirmNow` and `confirm`. See findings 1 and 2.
3. Probes: listed with each finding and point above.
4. Breaks: 24 small breaks, run with `./gradlew :consumer:jvmTest --tests '*MeasureOnArrival*' --tests '*PendingMeasure*' --tests '*PendingHost*' --tests '*NotMeasured*' --tests '*StateWrites*' --no-build-cache`. 21 exited 1 with a failure that matches the test name. The problem check, the `DisposableEffect` release and `offScreen = null` exited 0.
5. Each commit: `./gradlew :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :contract-tests:jvmTest :contract-tests:detekt --continue --configuration-cache` exited 0 on all seven commits, one run each.
6. Rules: no `!!`, `java.util.concurrent`, `synchronized` or `@Suppress` added to main code. Commit messages are one line with no trailer.
7. Documents: finding 3. `messages.md:84` still says "after their reports leave" for the 2026-12-16 state and corrects it later in the same paragraph.

## Commands on the head

| Command | Exit code |
|---|---|
| `./gradlew build -x functionalTest --continue --configuration-cache` | 1, only `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache", which fails because the run is root |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |
| 20 runs of `./gradlew :consumer:jvmTest --tests '*MeasureOnArrival*' --tests '*PendingMeasure*' --tests '*PendingHost*' --tests '*NotMeasured*' --rerun --no-build-cache --configuration-cache` | 0 in all 20 |
| The contract test, one JVM per run through JUnit with the test classpath of `:contract-tests:jvmTest`, 220 idle and 220 with all cores busy | 1 failure idle, 0 busy |

## Open questions

- Should the fix for finding 1 be part of this delivery or a change of design? Choice taken: it blocks this delivery, because `main` would confirm sizes it does not confirm today.
- Skipped: everything that needs a phone or an emulator.
