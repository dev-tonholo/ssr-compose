# Report: #346 slice 3, repair after the validation

The repair is landed on `crew/346-part-3-repair`, last code commit `8dbed3a`, made from `0dbfce46`. The three probes of the review are green after it. No phone and no emulator was used.

## Commits and groups

| Group | Commits, oldest first | Changed lines |
|---|---|---|
| 1. Held document without a measure pass | `260e73b` fix(consumer): measure a held document also without a measure pass (was `4b2d786`, plus one test), `d1d5eba` (was `f6b9374`), `4e1ad62` (was `cc88eff`, plus the KDoc), `dffcea9` fix(consumer): drop the sizes of a held document measured before a state write (new) | 781 (743 added, 38 removed) |
| 2. Measure and decide on arrival | `6022333` perf(consumer): measure and decide on a pending document when it arrives (`f58bac5`, `2ee9fcd`, `6d4a512`, the rule for `follow`, the texts) | 1177 (985 added, 192 removed) |
| 3. Contract test | `8dbed3a` (was `f0c11d0`, unchanged) | 210 (208 added, 2 removed) |

Group 1 is about 30 lines over the 750 of the brief. The added `PendingHost` test is the reason. Group 2 is under 1,200, so the text about the write observer stayed there.

## What changed beyond the two patches

- Moved into group 1: `owns` in its three files, the `onComposed` callback of `PendingScreen` (sizes only there), `measureOnce`, the field name `waiting`, and the two constants.
- Review point 3, `release()` in `PendingHost`: kept, with a new test. `PendingHost` stays composed for as long as `SsrScreen` does, but `SsrScreen` makes a new `PendingMeasure` when the screen, catalog version or app changes. Without the effect, a held component of the old one is not disposed.
- Review point 3, `offScreen = null` in `follow`: removed. A slot with something to decide on is composed again, which sets the field again, and a slot in use answers no by its count of 0. It only let go of one disposed tree early. This is from reading, and all tests pass without it.
- Patch A also had `offScreen = null` at the end of `composeHeld`. I removed it too. `composeHeld` now suspends, so that line could have cleared the tree of a `follow` that started meanwhile (from reading).
- ADR 0039: the paragraph moved to "Decision", after the paragraph of slice 1.

## Rulings

| Ruling | What I did |
|---|---|
| 1. Old sizes after a no | Patch A and Patch B. The `composeHeld` part is in group 1, the `follow` part in group 2. Rule 3f has the new sentences. |
| 2. Slot components are not faster | Added the text to R20. The slot change is out of scope and not done. |
| 3. Notification after a no | Kept, folded into the `perf` commit. The R20 text says it is only for speed. |
| 4. What the write observer hears | KDoc fixed in `4e1ad62`. R20 has the new text. |
| 5. Problem check has no failing break | Nothing in the repository. The checklist is in the design on another branch. |
| 6. Slot states in `owns` | Nothing, as ruled. |
| 7. Contract test without the `yield()` | Nothing, as ruled. |
| 8. `composeHeld` and `release` | R20 has the new text. |
| 9. Matching document for a host that is not measured | Nothing in the repository, it corrects the item brief. |
| 10. Smaller differences | Nothing. |

## Red output of the new tests

Patch B on `6d4a512a`, before Patch A: `./gradlew :consumer:jvmTest --tests '*SsrScreenNotMeasuredTest'`, exit 1. Both new tests:

```
expected:<ScreenApplied(revision=2, shown=false)> but was:<ScreenApplied(revision=1, shown=true)>
```

With Patch A the filtered tests of the brief exited 0.

The new `PendingHost` test, "given a held document and no measure pass, when the host takes another one, then it is disposed", with the `DisposableEffect` line left out: exit 1, `expected:<1> but was:<0>` on the count of disposed components. I saw this red with the test as it is in `260e73b` and as it is in the last commit.

## Breaks

Each was undone afterwards.

| Line left out | On | What failed |
|---|---|---|
| `forgetSizesBefore` in `composeHeld` | `dffcea9` | Both tests of Patch B |
| `forgetSizesBefore` in `composeHeld` | `8dbed3a` | "given a live screen a frame behind, when an unmeasured component grows" |
| `forgetSizesBefore` in `follow` | `8dbed3a` | "given a host that stopped measuring, when a component grows from an effect", 10 of 10 runs with `--rerun` |

A test fails for the `follow` call in every run, so I added no test on `Dispatchers.Main`. I did not repeat the breaks of the tests that the original commits brought.

## Probes of the review

Throwaway test and a throwaway hook in `follow`, right before `sendApplyNotifications`. Both were removed. "Before" is `6d4a512a` with the hook. "After" was run with Patch A and again on `8dbed3a`, with the same results.

| Probe | Before | After |
|---|---|---|
| Forced order | `shown=true`, report of 40 | `shown=false`, one report of 60, none of 40 |
| Background `Snapshot.withMutableSnapshot {}` loop, 3,000 rounds | 1 wrongly shown, 1 report of 40 | 0 wrongly shown, 0 reports of 40, 0 unanswered |
| Host that stopped measuring | report of 40, later `shown=true`, then 60 | `shown=false` with no report while gone, then only 60 |

## Commands

The gate is `./gradlew :consumer:jvmTest --rerun :consumer:testAndroidHostTest --rerun :consumer:detekt :contract-tests:jvmTest --rerun --continue --no-build-cache --configuration-cache`.

| Command | Commit | Exit |
|---|---|---|
| gate | `260e73b`, two runs, the second forced only the contract tests to run again | 1 each |
| gate | `d1d5eba`, `4e1ad62`, `dffcea9`, `6022333`, `8dbed3a` | 0 each |
| `./gradlew :contract-tests:jvmTest --rerun --no-build-cache` | `260e73b`, five runs | 0 each |
| the same | `4b2d786`, five runs | 0 each |
| `./gradlew build -x functionalTest --continue --configuration-cache` | `8dbed3a` | 1, only `LayoutlibRuntimeUnpackTest` "given a read-only home with no cache" (the run is root) |
| `python3 .ai/scripts/check-links.py` | `8dbed3a` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | `8dbed3a` | 0 |

The only failure of the gate on `260e73b` is "given a home tick with unchanged size", the known race that `main` repairs in `51f0fcba`. Its main code is the same as that of `4b2d786`.

`ConfirmedShowContractTest` on `8dbed3a`, 40 separate JVMs, three at a time, through `JUnitCore` with the classpath of `:contract-tests:jvmTest`: the slot test failed 0 times. The home tick test failed 3 times (the same known race).

## Stale text check

`git grep -n "composeHeld\|statesWrittenWhile\|from what that frame measured\|does not see writes" -- consumer specs docs .ai` hits `StateWrites.kt`, its test, `PendingHost.kt`, `PendingMeasure.kt` and rule 3f of `messages.md`. All are true. "does not see writes" has no hit.

## Skipped

Device tests and the phone run (no device). `functionalTest` (excluded by the common rules).

## Noticed and not changed

- `composeHeld` now suspends. If it is cancelled during its two turns, it does not drop the sizes. From reading, this happens only after its slot was released, so no decision uses them.
- `messages.md` still says "after their reports leave" for the 2026-12-16 state. Slice 1 corrects it.

## Open questions

- Group 1 has 781 changed lines, not at most about 750. Choice taken: keep the test that protects `release()` in the commit that has the line.
