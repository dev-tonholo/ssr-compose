# Run report: #346 slice 3, the four minor findings

All four findings are handled. No behaviour change, except that the old off-screen tree is freed sooner. No phone and no emulator was used.

## Result

The work branch is `crew/346-part-3-notes`, head and last code commit `dcd4bfa07d9a034721a09e696c304ec6fb769d06`. The base was `2be7cf2540de3e4f169706320c193615febd1d99`.

| Commit | Title | Changed lines |
|---|---|---|
| `79a0ac55` (was `0c07baa1`) | `perf(consumer): measure and decide on a pending document when it arrives` | 983 + 193 = 1,176 |
| `dcd4bfa0` (was `2be7cf25`) | `test(contract-tests): draw a slot component that grows from an effect` | 204 + 2 = 206 |

The commits up to `a2095c1e` are untouched. `dcd4bfa0` changed only because its parent changed. The change was made as a fixup commit and folded in with `git rebase -i --autosquash` and an automatic todo list. The base branch was not pushed to.

## Item 1: a pending document that follows a rejected one

A throwaway probe (`ZzFrameProbeTest`, removed, never committed) ran the real `SsrScreen` in a desktop scene on `Dispatchers.Main`. It waited 200 ms before each frame, so that work that needs no frame happened first. It counted the frames from the arrival of a matching pending document to `ScreenApplied`. The code was the base head.

| The matching document comes after | Frames to `ScreenApplied` | Frames to the queued report | New text first drawn in frame |
|---|---|---|---|
| a shown one | 2 | 0 | 1 |
| a rejected one | 4 | 2 | 3 |

The numbers were the same in 5 of 5 rounds. So the finding holds: the document after a rejected one is not measured on arrival, and it is decided two frames later than usual. I did not run the forced thread order of the review, so the old size on that path rests on the review's proof.

Command: `./gradlew :consumer:jvmTest --tests '*ZzFrameProbeTest' -i --configuration-cache`, exit 0. A first attempt exited 1 because the probe did not compile.

### Texts, before and after

`design/R20-measuring-on-arrival.md`, before:

> This is only for speed: no decision and no report may depend on when a notification arrives, because another thread that applies a snapshot can take it and deliver it late.

After:

> This is only for speed. On arrival, and for a held document composed outside a measure pass, no decision and no report may depend on when a notification arrives, because another thread that applies a snapshot can take it and deliver it late.

New paragraph in the same file:

> A pending document that directly follows a rejected one is different. The rejected tree still uses the slot, so the new document is not measured on arrival. It is measured in the next frame and decided after it, with no written state tracked. A write that another thread announces late can still give an old size there.

`contracts/messages.md`, rule 3f, before:

> A size measured before a component was seen writing Compose state is neither used for that decision nor reported. The component is measured again first.

After:

> A size measured before the consumer saw a component write Compose state is neither used for that decision nor reported. A write it did not see in time can leave an old size. The next measurement corrects it, and the producer still applies it.

`docs/limitations.md`, one sentence added under "App components that change their own size":

> The same can happen to an update that comes right after one whose sizes did not match, when another thread delivers the component's state change late.

## Item 2: `ScreenApplied` before its report

Checked in `ReportApplier.kt`. After `shown = false`, `applyReport` still takes a report for that revision. It asks for a new read when the size is applied, or when it confirms a size of the declined frame (`pendingShowDeclined`). So the late report is applied.

`contracts/messages.md`, rule 3f, second bullet, before:

> A pending document that is not confirmed is not shown. The consumer sends what it measured and then `ScreenApplied` with `shown = false`.

After:

> A pending document that is not confirmed is not shown. The consumer sends what it measured and then `ScreenApplied` with `shown = false`. When it dropped the sizes and has not measured again, `ScreenApplied` leaves first, and the producer still applies the report that follows.

## Item 3: the last off-screen tree is kept

`follow` now sets `offScreen = null` right after `release()`. Nothing reads the old tree before the slot sets a new one:

- `confirms` and `forgetSizesBefore` in `follow` run after `measureOnce`. A free slot composes there and sets `offScreen` again. A slot still in use has no placeables, and both do nothing for such a slot, with or without the old tree.
- `composeHeld` calls only `forgetSizesBefore`, which returns when there is no tree and does nothing for a slot with no placeables.

No test for the memory, as the brief says. Every existing test of the four tasks below stays green.

## Item 4: the live screen check in `confirms`

It cannot change between `canMeasure` and `confirms`, so the line and the parameter are removed. There is no new test.

- `canMeasure` passes only when the shown document of the session is the one the host was composed with.
- The host gets `shown` straight from the session state (`SsrScreen`, `ScreenContent`, `PendingHost`). `composedWith` has no other caller.
- The session state has two writers, `SessionDocuments.replace` and `SessionDocuments.confirm`. Both set the pending document to null before they write the state.
- So a new shown document during the two `yield()` calls means the arriving document is no longer pending. `follow` checks `isPending(next)` before it calls `confirms`, with no suspension in between.

This rests on reading the code. A test could make the line matter only by calling `composedWith` from a component's effect, which the app has no way to do.

## Commands

Each Gradle shell had `LANG` and `LC_ALL` set to `C.UTF-8`.

| Command | On | Exit code |
|---|---|---|
| `./gradlew :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :contract-tests:jvmTest --continue --configuration-cache` | `79a0ac55` | 0 |
| the same | `dcd4bfa0` | 0 (consumer tasks up to date, its sources are the same) |
| `./gradlew build -x functionalTest --continue --configuration-cache` | `dcd4bfa0` | 1, only `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache" (the run is root) |
| `python3 .ai/scripts/check-links.py` | `dcd4bfa0` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | `dcd4bfa0` | 0 |

## Skipped

- Device tests, phone checks and `functionalTest`: no device, and outside the brief.
- New tests and their red runs: items 1 and 2 are texts, item 3 frees memory, item 4 removes a line that cannot act.
- The skill `rafaeltonholo-skills:kotlin-coroutines-guidance` is not on this machine.

## Noticed and not changed

- A live screen one frame behind the session also sends a pending document to the frame path, where no written state is tracked. The new R20 paragraph names only the case after a rejected document.
- By reading, not run: after a rejected document that a layout took over, `waiting` holds the empty handle of the next arrival, so `composeHeld` returns at once for that document. If the host then stops being measured, the R20 sentence about answering with no measure pass may not hold for it in full. Worth a probe in a follow-up.
- By reading: the late report of item 2 is dropped by the consumer if a newer `Screen` arrived first. The newer document is then measured on its own.

## Open questions

- Should the second item of "Noticed" get a follow-up? Choice taken: left alone, it is outside the four findings.
