Crew role: worker · Dispatched by: engineering-manager · Item: 383-device-indexes

# The device's indexes after a patch (#383, T144, slice 2)

## Goal and why

The consumer builds its indexes by walking the whole document on every update. With a patch it knows what changed, so it can build the new indexes from the old ones. This task adds that: one function that takes the held `AppliedDocument`, a `DocumentPatch`, the density and `pending`, and gives a `ReconcileResult`, equal to what the reconciler gives for the whole document. Nothing calls it yet outside tests, and nothing changes on the wire.

## Size and reason

Complex. Every index has its own rule for what to keep, and a wrong one shows only later, on a screen with slots or nested scrolls.

## Skills

`build-and-verify` for every build and test. `system-architecture` before you judge a boundary. Follow the rules in `common.md` on tests first and clean code.

## Facts and decisions

- Base: commit 125e0d09eb4e9d54245245b0a9b8fc06ecb51939 on branch `feat/382/document-patch`. Your branch: `feat/383/device-indexes`. The base has `IndexedDocument.of`, `IndexedDocument.patched(patch)`, `PatchedDocument` (`indexed`, `changedNodes`, `leftIds`, `changesOrder`), `PatchDoesNotFitException` in `core`, and `RandomDocuments` in `core-testing`.
- The design is `specs/001-consumer-catalog-bridge/design/R20-sending-only-what-changed.md`. The owner approved it. Read whole: "The device's indexes" with its table, "Slice 2", and the invariants 6, 7 and 8. The design decides. If the code cannot follow it, stop and report.
- All paths below are under `consumer/src/commonMain/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/`.
- `AppliedDocument.kt:11` holds `document`, `nodesById`, `componentsById`, `slotParents`, `askedIds`, `drawOrder`, `scrollIndexes`, `measurable`. It gets `indexed: IndexedDocument` in place of `document` and `nodesById`. Keep `document` and `nodesById` as properties that read from `indexed`, so the readers do not change.
- `ReconcileResultAssembly.kt` builds the maps for a whole screen in `indexNodes`, from the pre-order list of `DocumentReconciler.kt`. For a whole screen `parentsById` comes from the same walk or from `IndexedDocument.of`. Take the one that does not add a second walk over the tree when `core` allows it, and say in the report which one it was. `IndexedDocument` has a private constructor, so do not work around that.
- `asConfirmed()` in `AppliedDocument.kt` walks the whole document. The confirmed form of a patched document must not: it is the same apply once more, with one `nodes` entry with `measured = true` for each asked component, as the design says.
- `drawOrder` gives each component on the draw path its number in pre-order. A component in a variant that is not selected is not in it (`collectPreOrder`, `variantOnDrawPath`). A component in a slot is in it.
- `slotParents` names the nearest slot around a component, also through boxes and scrolls (`collectPreOrder` passes `entry.slotParent` on).
- `scrollIndexes` has only scrolls outside every slot. `reusableScrollIndex` in `ReconcileResultAssembly.kt` keeps the held index when `ScrollIndex.matches` holds.
- `measurable`: see `checkMeasurable` in the same file. The changed nodes only, or every node after a change of the density.
- `DocumentChanges.changedNodes` of the reconciler holds each node whose object changed, the parents up to the root too. `changedComponentIds` are the components among them. `leftComponentIds` are the held components that the new document has not.
- The order of `askedIds` has no meaning and may differ.
- Input is large: 10,000 rows is a real screen. No recursion over the tree, no walk over every node except the two that the design names. The maps may be copied.
- The phone gate of slice 1 passed on 2026-12-24: one changed text on 1,000 rows is decoded and applied in 10.9 ms at the 95th percentile on the Moto G6, and the limit was 30 ms. That leaves the design's 20 ms for the indexes of the device.
- The history of the base will be cleaned later without a change of its files. Put your commits on the base as it is and do not rewrite or repair the commits below yours.

## Files to change

- New: `PatchedDocumentAssembly.kt`, `DrawOrder.kt`.
- Changed: `AppliedDocument.kt`, `ReconcileResultAssembly.kt`, `DocumentReconciler.kt`.
- Test: `consumer/src/commonTest/kotlin/dev/tonholo/ssrcompose/consumer/internal/document/PatchedDocumentAssemblyTest.kt`, and a file of helpers if it gets long. The tests that build an `AppliedDocument` by hand change only as far as its constructor asks.

## Example

The held document has the scroll 2 outside slots with the rows 10 and 11, and row 10 holds the component 12, which was measured. The patch changes the text of row 11. After it, `drawOrder`, `slotParents`, `componentsById` and `askedIds` have the same content as before, `scrollIndexes[2]` is the same object when no position in the scroll changed, `changes.changedNodes` holds 1, 2, 11 and the text, and `changes.leftComponentIds` is empty. When the patch puts the row 13 with the component 14 (`measured = false`) on top, `drawOrder` is 14 to 0 and 12 to 1, `askedIds` is `[14]`, and `confirmed` has 14 measured and no asked id.

## Commands

- `./gradlew :consumer:jvmTest --tests '*PatchedDocumentAssemblyTest'` while you work. A pass is exit 0.
- `./gradlew :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :contract-tests:check` on each commit.
- The full check of `common.md` once, on the last code commit.

If Maven Central answers with 403, 404 or 429, use its Google mirror https://maven-central.storage-download.googleapis.com/maven2/ through an init script outside the repository, never in a commit.

## Done

- The 9 tests of the table in "Slice 2" exist with the names of the design. Each was seen red before the code and red again with the break the table names. Give the failed assertion of each in the report.
- Test 1 runs at least 500 random documents with a random change each, with fixed seeds, in under 10 seconds. The random changes also swap two slots that hold components, in a node that stays and in a subtree that goes to another parent. It compares every index, `measurable`, `changes` and the confirmed form with those of `DocumentReconciler.reconcile` on the whole document.
- Test 6 counts reads of a child list, as `FakeCountingChildren` does in `consumer/src/commonTest` (search for it).
- The existing reconciler tests pass without a change of what they assert.
- The report gives the memory `parentsById` adds to a held document of 1,000 rows, measured on the JVM, and how you measured it.
- At most 1,200 changed lines.

## What could go stale

Search `docs/`, `specs/` and `.ai/` for `AppliedDocument` and `nodesById`. Correct a sentence that your change makes wrong. The sentence at the top of the design that says what is built needs this slice.

## Out of scope

`ConsumerSession`, `SessionDocuments`, the messages, the producer, figures from a phone.

## When stuck

Two tries on the same problem, then stop and write what you saw into the report.

## Report

As `common.md` says, `crew/report-382-device-indexes`.
