# Report: 382-device-indexes-repair

Verdict: DONE. One open point on the 15% line, see "Open questions".

## What I did

A whole screen is now confirmed with `withEveryComponentMeasured()` and `IndexedDocument.of(...)` (`confirmedByReindexing`). A patch is confirmed with a patch of the asked components, as before (`confirmedByPatching`). Each caller names its way. The KDoc follows. `core` did not change.

- Base: `bb2245a868e4925d13d45d1d8966d63b05778b8e`
- Branch: `fix/383/device-indexes`
- Last code commit: `ad5cbee perf(consumer): confirm a whole screen by indexing it again`

## Times

Time of the confirm step alone, on a desktop JVM with 4 cores. Each cell is the median of 7 rounds. Each round is one JVM with the median of 50 runs after 200 warm-up runs. Memory is allocated bytes per confirm, used in place of an object count. The machine is noisy, so the range of the 7 rounds is in brackets.

Rows are a box with a text and a component. "Before" is `125e0d09e`, "base" is `bb2245a86`, "now" is `ad5cbee`.

| Rows | Case | Before, ms | Base, ms | Now, ms | Before, MB | Base, MB | Now, MB |
|---|---|---|---|---|---|---|---|
| 1,000 | whole, 1 asked | 0.55 (0.46-0.73) | 0.31 (0.22-0.53) | 0.46 (0.39-0.92) | 0.93 | 0.30 | 1.09 |
| 1,000 | whole, all asked | 0.61 (0.49-0.91) | 1.38 (1.04-2.19) | 0.50 (0.46-1.06) | 1.05 | 2.52 | 1.23 |
| 1,000 | patch, 1 asked | 0.54 (0.38-0.69) | 0.21 (0.14-0.26) | 0.20 (0.17-0.44) | 0.93 | 0.30 | 0.30 |
| 10,000 | whole, 1 asked | 7.28 (4.93-8.69) | 1.87 (1.62-2.28) | 8.22 (5.91-10.67) | 9.73 | 3.11 | 11.62 |
| 10,000 | whole, all asked | 8.34 (6.50-11.65) | 21.82 (17.99-24.72) | 9.63 (7.71-15.70) | 11.01 | 25.41 | 12.98 |
| 10,000 | patch, 1 asked | 7.30 (5.47-8.63) | 1.89 (1.43-2.23) | 1.93 (1.40-2.89) | 9.73 | 3.11 | 3.12 |

`125e0d09e` has no patch path in the consumer. Its "patch" row is the confirm of the whole screen after the patch, so it repeats "whole, 1 asked".

A whole screen with only 1 asked component is slower than on the base (8.2 ms against 1.9 ms at 10,000 rows). This follows from the decision that the caller chooses and no count does.

Parts of "whole, all asked" now, one extra run, each timed alone:

| Rows | `withEveryComponentMeasured()` | `IndexedDocument.of` | components map |
|---|---|---|---|
| 1,000 | 0.40 ms | 0.19 ms | 0.07 ms |
| 10,000 | 6.20 ms | 3.02 ms | 0.35 ms |

At 10,000 rows with all asked, now is about 15.5% slower than before the delivery (9.63 against 8.34 ms). With 1 asked it is about 13% slower. At 1,000 rows it is not slower. The ranges overlap, so the 15.5% is at the edge of what this machine can tell.

What `core` could offer: a way to get the confirmed `IndexedDocument` from the pending one. Measuring does not change the shape of the tree, so `parentsById` can be shared, and `nodesById` can be filled in the same walk that measures. That removes the second walk and the new parents map. I did not build or measure it.

The measurement was a temporary test in temporary worktrees. It is not committed.

## Tests

- The patch case already exists: `PatchedDocumentAssemblyTest`, "given a pending patch, when assembled, then its confirmed form equals the whole document's", and the random cases that compare `confirmed` with the reconciler's.
- The whole-screen case was missing. Added in `DocumentReconcilerTest`: "given a pending Screen with components in slots, when reconciled, then confirmed maps hold its own nodes".

The behaviour does not change, so the new test has no red run first. It passed on the base code. It was checked by breaking the code, and each break was undone with the reverse edit (the file matched its copy after).

| Break | Failing tests and assertion |
|---|---|
| the components map keeps the old node of one component | new test, `assertSame` of each component against `componentsById`; "given an asked component in a slot under a scroll, ...", `componentsById` all measured; "given a random document and a patch, ...", `assertSameResult`. 33 tests, 3 failed |
| the patch leaves one asked component out | "given a pending patch, ...", `assertEquals` on the confirmed document; "given a random document and a patch, ...", `assertSameResult`. 33 tests, 2 failed |

No existing test changed what it asserts.

## Commands

All Gradle commands ran with `-I <init script>`, see below.

| Command | Exit |
|---|---|
| `./gradlew :consumer:jvmTest --tests '*PatchedDocumentAssemblyTest' --tests '*DocumentReconciler*' --configuration-cache` with the new test on base code | 0 |
| `./gradlew :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt --configuration-cache` | 0 |
| the first command with each break | 1, 1 |
| `./gradlew build -x functionalTest --continue --configuration-cache` | 1 |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The full build had one failure: `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache", which is expected as root.

Gradle could not resolve dependencies on this machine without a mirror. An init script outside the repository added the Google mirror of Maven Central. The first run without it failed (exit 1).

## Skipped

Nothing that needs a device was run. No rendering changed.

## Noticed and not changed

`specs/001-consumer-catalog-bridge/design/R20-working-by-change.md` still names `AppliedDocument.asConfirmed`, which is now two functions. Texts in `specs/` are out of scope.

## Open questions

- Is about 15% on 10,000 rows acceptable, or should `core` get the addition above? I kept the decision and changed nothing in `core`, as the brief says.
