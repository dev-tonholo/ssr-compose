# 382-find-changes

Result: done. `changesBetween` is written and its 11 tests pass. The full check has one failure besides the known one, and the base commit has it too.

## What I did

- Branch `feat/382/find-changes` from `73fcb7ee8375d8736f62eff2c09f5846ecc26c83`.
- One commit, the last code commit: `0a8b0a9a802bb2e760f1a5bec17c80e757c329e5` `feat(producer): find what changed between two documents`.
- 4 new files, 795 added lines: `DocumentDiff.kt`, `ChildListDiff.kt`, `DocumentDiffTest.kt`, `PlainPatch.kt`.
- `MAX_WRITTEN_SHARE = 0.5f` is the limit. Nothing calls `changesBetween` yet.

## Commands

Gradle ran with `export LANG=C.UTF-8 LC_ALL=C.UTF-8` and `-I <mirror init script outside the repository>`. Without the script, plugin resolution failed (`kotlin-gradle-plugins-bom:2.4.21` not found on the plugin portal).

| Command | Exit |
|---|---|
| `./gradlew :producer:test --tests '*DocumentDiffTest'`, no init script | 1, resolution |
| The same with the init script, against a stub | 1, 11 of 11 failed |
| `./gradlew :producer:test --tests '*DocumentDiffTest' :producer:detekt --continue` | 0 |
| `./gradlew :producer:test :producer:detekt --configuration-cache`, on the committed code | 0 |
| `./gradlew build -x functionalTest --continue --configuration-cache` | 1, see below |
| `./gradlew :contract-tests:testAndroidHostTest --tests '*PublicSignatureMarkerTest'` on the base commit | 1, same failure |
| `python3 .ai/scripts/check-links.py` | 0 |
| `python3 .ai/scripts/sync-agents.py --check` | 0 |

## Full check failures

- `LayoutlibRuntimeUnpackTest`, "given a read-only home with no cache". The known one for a root user.
- `contract-tests`, `PublicSignatureMarkerTest`, "given the compiled core-testing classes, when public signatures are scanned, then none names a marked type". `RandomChange` in `core-testing` names `DocumentPatch` and `ScreenDocument` in public signatures. It fails the same way on the base commit. I did not change `core-testing`, which is out of scope. It should be fixed on `feat/382/document-patch` before that reaches `main`.

## Red before the code

The stub returned `DocumentPatch()` for every pair.

| Test | Failed assertion |
|---|---|
| 1 | `assertEquals(expected = next, actual = result)` |
| 2 | `Box.id`: `assertEquals(expected = next, actual = base.withPatch(patch))` |
| 3 | `assertEquals(listOf(SCROLL_ID), patch.nodes.map { it.id })`, was `[]` |
| 4 | `assertEquals(listOf(FIRST_ROW_ID), insertedIds(patch))`, was `[]` |
| 5 | `assertEquals(listOf(NEW_ROW_ID, NEW_ROW_ID + 1), insertedIds(patch))`, was `[]` |
| 6 | `assertEquals(expected, patch)`, patch was empty |
| 7 | expected null, was `DocumentPatch(nodes=[], lists=[])` |
| 8 | `assertEquals(listOf("Row 0"), inserted texts)`, was `[]` |
| 9 | `assertEquals(expected = next, actual = result)` |
| 10 | `assertEquals(expected, patch)`, patch was empty |
| 10,000 rows | `assertEquals(DocumentPatch(nodes = listOf(changed row)), small)`, patch was empty |

The first run of test 8 failed for a wrong reason: the screen used `BasicText`, so the read was `NotSendable`. The test now uses `ScaledBasicText`, and the row above is from the second red run.

## Breaks

Each was made once and undone. The source was then compared with a copy and matched.

| Test | Break | Failed assertion |
|---|---|---|
| 1 | The common end is left out of the kept pairs | `IllegalArgumentException: The id 7 is repeated` when applied |
| 2 | Own fields compared without `semantics` of a text | `Text.semantics`: applied document differs |
| 3 | Children paired by position | `assertNotNull(patch)`, was null |
| 4 | Greedy pairing instead of the longest run | `assertNotNull(patch)`, was null |
| 5 | The whole middle sent | `assertNotNull(patch)`, was null |
| 6 | Each moved node written | `assertEquals(expected, patch)`, the row was in `nodes` |
| 7 | No limit | expected null, was a patch |
| 8 | `key(item)` removed from the screen | `assertNotNull(patch)`, was null |
| 9 | Slot names not compared | slot orders expected `[[footer, header]]`, was `[[header, footer]]` |
| 10 | Common start matched by id alone | `assertEquals(expected, patch)`, a component was in `nodes` |
| 10,000 rows | A list searched once per child | `50045005 reads` for the reversed rows, over 100,000 |

The drop of the limit also turned the 10,000 rows test red.

## How a new field is caught

- Own fields are compared with the data class `equals` after `copy` empties the child lists, so a new field of any kind of node, or of `SlotContent`, is compared with no edit. A new kind of node does not compile until the `when` blocks name it.
- Test 2 reads the instance fields of each of the 5 node classes by Java reflection, which are the constructor parameters. It fails with "Give each field a change" until a new field has a changed value in the test. It then applies the patch and compares the documents.
- A new field that holds child nodes would need a new branch in `childLists`, `childrenIn` and `withoutChildren`. Test 2 fails for it once it has a change.

## Test 1

500 seeds, 1,000 pairs (a random change, and an unrelated document). 472 pairs had a patch and were applied and compared. The other pairs gave null. It took 0.45 s.

## Skipped

- Anything that needs a device. This task has no device step.
- A second reviewer. This run is the worker only.

## Noticed and not changed

- `PlainPatch.kt` is meant to be replaced by `IndexedDocument.patched` from `core`.
- `tasks.md` is as it was. T143 stays open.

## Open questions

- The root is in no child list, so it cannot go to `places`. A root that only moved goes to `nodes`. This is the choice that keeps the patch correct.
- `PublicSignatureMarkerTest` fails on the base. I left it, as `core-testing` is out of scope.
