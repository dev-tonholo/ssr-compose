# Run report: the device's indexes after a patch (#383, T144, slice 2)

Result: done. Branch `feat/383/device-indexes`, last code commit `a03d234` (head `bb2245a`, docs only), on base `125e0d0`. 602 lines added, 21 removed.

## What was done

- `4e92863` refactor(consumer): hold the indexed document in the applied document. `AppliedDocument` holds `indexed`; `document` and `nodesById` read from it. `asConfirmed()` is one more patch apply.
- `a03d234` feat(consumer): build the device's indexes from a patch. New `PatchedDocumentAssembly.kt` and `DrawOrder.kt`, and the tests with their helpers.
- `bb2245a` docs(spec): the status sentence at the top of R20 now names slice 2.

`parentsById` for a whole screen comes from `IndexedDocument.of`, which is a second walk. Its constructor is private and `core` has no way to build one from maps. When the reconciler returns the held document, the held index is reused and there is no walk.

`asConfirmed()` uses the patch apply for whole screens too, not only for patched ones, so there is one path.

The searches for `AppliedDocument` and `nodesById` in `docs/`, `specs/` and `.ai/` found no other sentence that this change makes wrong.

## Commands

All Gradle runs had an init script outside the repository that points Maven Central to the Google mirror, after a 429.

| Command | Exit |
|---|---|
| `./gradlew :consumer:jvmTest :consumer:testAndroidHostTest :consumer:detekt :contract-tests:check` on `4e92863` | 0 |
| `./gradlew :consumer:jvmTest --tests '*PatchedDocumentAssemblyTest'` with the stub | 1 (9 of 9 failed) |
| the same with the code | 0 |
| the four gate tasks, first run on the second commit | 1 (three lines over 120, fixed) |
| the four gate tasks on the content of `a03d234` | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` | 1, only `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache" |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

The first try, with no init script, and the second, with a partial one, failed to resolve plugins and ran no task of this work.

## Red before the code

With `assemble` as `TODO()`, each of the 9 tests failed with `kotlin.NotImplementedError` at its Act line.

## Red with each break

Each break was made in the source, run, and reverted.

| Test | Break | Failed assertion |
|---|---|---|
| 1 | keep the held `drawOrder` | `drawOrder, slot swap of seed 0` |
| 2 | drop one asked id in `asConfirmed` | `assertEquals(documentOf(box(2, outer)).withEveryComponentMeasured(), confirmed.document)` |
| 3 | build all scroll indexes again | `expected same ScrollIndex, was not` |
| 4 | keep the held `measurable` | `assertFalse(result.applied.measurable.isMeasurable)` |
| 5 | left ids from the cut nodes, before moved ones are put back | `assertEquals(setOf(5), result.changes.leftComponentIds)` |
| 6 | fill `nodesById` by a walk | `assertEquals(readsBefore, counted.reads)`, 8 and 10 |
| 7 | do not visit a held subtree that moved | `expected null, but was SlotParent(componentId=2, slotName=body)` |
| 8 | scroll indexes for changed scrolls only | `scroll indexes, leaves a slot` |
| 9 | keep the entry of a held scroll | `assertTrue(result.applied.scrollIndexes.isEmpty())` |

## Test 1

500 seeds. Each gives two random changes, one on top of the other, and one swap of two slots that hold components: in a card that stays (even seeds) and in a card that goes to another parent (odd seeds). The random edits of `core-testing` do not promise those two swaps, so the test builds them. 1 case in 10 also changes the density. It runs in 3.5 s.

## Memory of `parentsById`

About 113 KB (113,347 to 113,656 bytes) for one held document of 1,000 rows, 2,001 entries. Measured on the desktop JVM with a temporary test that was not committed: used heap after six `System.gc()` calls, before and after keeping the `parentsById` of 200 calls of `IndexedDocument.of`, divided by 200, three rounds. It is not an Android figure.

## Skipped

Everything that needs a device or an emulator.

## Noticed and not changed

- A patched list is a plain list, not `ReconciledNodes`, so `PlacedNodes` compares every position of a changed list. This is main thread work that slice 3 may want to look at.
- A whole screen now costs the extra walk of `IndexedDocument.of`. Nothing measured it on a phone.
- As in the reconciler, `measurable` checks every node also when the held document was not measurable. The design names only the density case.
- `tasks.md` T144 covers slices 2 and 3, so it is not ticked.

## Open questions

1. `core` can give a new object to a node that is equal to the held one: a node inside an inserted subtree that is not the root of it, when something else in that subtree changed, or an entry of `nodes` that changes nothing. The reconciler keeps the held object there. Choice taken: `core` is unchanged, the assembly holds the objects of `core`, and `changes` lists only nodes whose fields, slot order or child ids differ, and the nodes above them. So `changes` equals the reconciler's. The object identity does not: `componentIdsDifferingFrom` can name such a component. Should `core` keep the held object at every depth?
2. The design's name for test 5 makes a line of 124 characters. Choice taken: "in the left ids" became "in leftIds". Should the design table follow?
