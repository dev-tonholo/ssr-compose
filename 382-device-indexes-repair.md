Crew role: worker · Dispatched by: engineering-manager · Item: 382-device-indexes-repair

# Confirm a whole screen as fast as before (#383, repair of slice 2)

## Goal and why

When a whole screen waits for sizes, the app prepares a second form of it with every component measured. A review measured that this became two times slower and makes more objects when many components wait, which is the case each time a screen opens. On a slow phone that time is added to the first picture. Whole screens go back to the old speed, and patches keep the new fast way.

## Size and reason

Small, about 60 changed lines. The two ways exist already; the work is to use each where it is the fast one, and to measure it.

## Skills

`build-and-verify` for every build and test. Follow the rules in `common.md` on tests first and clean code.

## Facts and decisions

- Base: `feat/383/device-indexes` at `bb2245a868e4925d13d45d1d8966d63b05778b8e`. Your branch: `fix/383/device-indexes`, from that commit.
- All paths are under `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/`.
- `AppliedDocument.asConfirmed()` is called in two places: `DocumentReconciler.kt:49` for a whole screen, `PatchedDocumentAssembly.kt:21` for a patch.
- Today it makes a `DocumentPatch` with one node for each asked component and applies it. That is right for a patch, where one or a few components wait. For a whole screen all components can wait.
- The review measured 10,000 rows with every component asked, on a desktop JVM: 9.4 ms before the delivery and 19.1 ms now, 320,000 objects before and 848,000 now.
- Before the delivery (`git show 125e0d09e:consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/AppliedDocument.kt`) it called `document.withEveryComponentMeasured()` and walked the result once for the two maps.
- Decision: a whole screen is confirmed with `withEveryComponentMeasured()` and `IndexedDocument.of(...)`. The components map comes from the ids it already has. A patch is confirmed as now. Each caller names the way it wants, there is no count or limit that chooses. Good names at the call site matter more than one shared function.
- `core` does not change. If `IndexedDocument.of` alone makes the whole screen more than 15% slower than before the delivery, keep the decision, and write the numbers and what `core` would have to offer into the report.

## Files to change

- `AppliedDocument.kt`, `DocumentReconciler.kt`, `PatchedDocumentAssembly.kt`.
- Tests only when a case below has none yet: `consumer/src/commonTest/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/`.

## Tests

The behaviour stays the same, so the existing tests are the net. Check that these two exist, and write the one that is missing:

| Behaviour | Break that must make it fail |
|---|---|
| a whole pending screen with components inside slots of components: the confirmed form has every component measured, no asked ids, and both maps hold the nodes of the confirmed document itself (`assertSame`) | keep the old node of one component in the components map |
| a pending patch: its confirmed form equals the confirmed form of the whole document (design, slice 2, test 2) | leave one asked component out |

## Measure

A throwaway test, not committed: median of 50 runs after 200 warm-up runs, in one JVM, on 1,000 and 10,000 rows of a text and a component. Compare `125e0d09e`, `bb2245a86` and your last commit, for a whole screen with 1 asked component and with all asked, and for a patch with 1 asked component. Give ms, and objects made if you can count them simply. No assertion on time in a committed test.

## Example

A screen with 1,000 rows opens, and no component has a size yet. `DocumentReconciler.reconcile(..., pending = true)` gives `confirmed` in about the time it took at `125e0d09e`. Then one component changes and comes as a patch with `pending = true`: `PatchedDocumentAssembly.assemble` gives `confirmed` without a walk over the 1,000 rows, as at `bb2245a86`.

## Commands

- `./gradlew :consumer:jvmTest --tests '*PatchedDocumentAssemblyTest' --tests '*DocumentReconciler*' --configuration-cache` while you work
- `./gradlew :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt --configuration-cache` on each commit
- `./gradlew build -x functionalTest --continue --configuration-cache` once, on the last commit, since the review stopped before it ran one

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

## Done

- One or two commits, each builds and passes alone.
- The table of times in the report.
- No existing test changed what it asserts.

## What could go stale

The KDoc of `asConfirmed`. The design says in "The device's indexes" how the confirmed form of a patch is made; that stays true.

## Out of scope

`core`, `producer`, `ConsumerSession`, every text in `specs/` and `docs/`.

## When stuck

Two tries on the same problem, then stop and write what you saw into the report.

## Report

As `common.md` says, `crew/report-382-device-indexes-repair`. Verdict: DONE, PARTLY DONE or BLOCKED.
